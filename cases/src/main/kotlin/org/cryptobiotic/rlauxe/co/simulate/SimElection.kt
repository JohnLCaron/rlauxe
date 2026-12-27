package org.cryptobiotic.rlauxe.co.simulate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.AuditableCard
import org.cryptobiotic.rlauxe.core.CardPool
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.CountyPools
import org.cryptobiotic.rlauxe.core.SamplingCardIF
import org.cryptobiotic.rlauxe.core.StyleIF
import org.cryptobiotic.rlauxe.estimate.AssertionTrialIF
import org.cryptobiotic.rlauxe.estimate.AuditTrialTask
import org.cryptobiotic.rlauxe.estimate.EstimateFastAudit
import org.cryptobiotic.rlauxe.estimate.removeContestsAndSample
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.ConcurrentTask
import org.cryptobiotic.rlauxe.util.ConcurrentTaskRunner
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.showDecilesShort
import org.cryptobiotic.rlauxe.workflow.AuditRound
import org.cryptobiotic.rlauxe.workflow.AuditType
import org.cryptobiotic.rlauxe.workflow.ClcaAssertionAuditor
import org.cryptobiotic.rlauxe.workflow.Config
import org.cryptobiotic.rlauxe.workflow.ContestRound
import org.cryptobiotic.rlauxe.workflow.runClcaAuditRound
import kotlin.math.sqrt

// all the trials for one error rate
class SimElection(val topdir: String, val errorRate: Double?) {
    val auditRecord = CountyAuditRecord.readFrom(topdir)!!
    val contestsUAs = auditRecord.contests
    val config: Config
    val cardStyles = auditRecord.readCardStyles()
    val cardPools = auditRecord.readCardPools()

    val fastCards: List<SamplingCardIF>
    val infos: List<ContestInfo>
    val sortedManifest: SortedManifest
    val countyPools: List<CountyPools>?

    init {
        println("-----------------------------------------------------\nerrorRate = $errorRate")
        config = Config.changeAuditType(auditRecord.config, AuditType.CLCA)

        val fastIteratorOrNull: CloseableIterable<SamplingCardIF>? = auditRecord.readFastSamplingCards(cardStyles)
        if (fastIteratorOrNull == null) throw RuntimeException("no FastSamplingCards")
        val fastIter = fastIteratorOrNull

        // can we share one set of fastCards, and just have different permutations ??
        fastCards = mutableListOf<SamplingCardIF>()
        fastIter.iterator().forEach { fastCards.add(it) }

        countyPools = auditRecord.readCountyCardPools(cardStyles)
        if (countyPools == null) throw RuntimeException("no countyPools")

        sortedManifest = auditRecord.readSortedManifest(cardStyles) // needed ??
        infos = contestsUAs.map { it.contest.info() }
    }

    fun run(ntrials: Int, nthreads: Int): List<AuditResult>  {
        val stopwatch = Stopwatch()

        val tasks = mutableListOf<SimulationTrialTask>()
        repeat(ntrials) { run ->
            tasks.add(SimulationTrialTask(topdir, run+1, config, auditRecord, fastCards, infos, cardPools, cardStyles, sortedManifest, countyPools!!, errorRate))
        }

        // run concurrently
        val trialResults: List<AuditResult> = ConcurrentTaskRunner<AuditResult>().run(tasks, nthreads)

        println("took $stopwatch for $ntrials trials")
        return trialResults
    }

    // runs all the rounds of one trial
    class SimulationTrialTask(
        val topdir: String,
        val trial: Int,
        val config: Config,
        val auditRecord: AuditRecord,
        fastCards: List<SamplingCardIF>,
        infos: List<ContestInfo>,
        val pools: List<CardPool>?,
        val styles: List<StyleIF>,
        val sortedManifest: SortedManifest,
        val countyPools: List<CountyPools>,
        val errorRate: Double?,
    ) : ConcurrentTask<AuditResult> {

        val simManager: SimMvrManager
        val auditRounds = mutableListOf<AuditRound>()

        init {
            // SimMvrManager(val auditRecord: AuditRecord,
            //                    val auditRounds: List<AuditRound>,
            //                    fastCards: List<SamplingCardIF>,
            //                    infos: List<ContestInfo>,
            //                    val pools: List<CardPool>,
            //                    val styles: List<StyleIF>,
            //                    val sortedManifest: SortedManifest,
            //                    val countyPools: List<CountyPools>,
            //                    val errorRate: Double)
            simManager = SimMvrManager(auditRecord, auditRounds, fastCards, infos, pools, styles, sortedManifest, countyPools, errorRate)
        }

        override fun name() = "SimulationTask-$trial"

        override fun run(): AuditResult {
            val stopwatch = Stopwatch()

            var roundIdx = 1
            val previousSamples = emptySet<Long>()

            // cant reuse firstRound;  we are changing something in it
            // read first round in from disk for each trial
            val localAuditRecord = CountyAuditRecord.readFrom(topdir)!!
            val firstRound = localAuditRecord.rounds.first()
            auditRounds.add(firstRound)

            // restimate need based on the currrent permutation
            val estimate = EstimateFastAudit(
                topdir = "simulate round $roundIdx",
                config,
                firstRound.roundIdx,
                firstRound.contestRounds,
                pools,
                styles,
                simManager.samplingCards(),
                simManager.batchMap,
            )
            val need: Map<Int, List<Int>> = estimate.run()
            // need.toSortedMap().forEach { println(it) }

            var currentRound = firstRound
            var complete = false

            while (!complete) {
                removeContestsAndSample(
                    config.round.sampling,
                    simManager.samplingCards(),
                    currentRound,
                    previousSamples = previousSamples,
                )

                complete = runClcaAuditRound(
                    config, currentRound, simManager, currentRound.roundIdx,
                    auditor = ClcaAssertionAuditor(), onlyTask = null
                )
                // println("auditRound = $currentRound")

                if (!complete) {
                    currentRound = currentRound.createNextRound() // !targeted dont go on
                    roundIdx++
                    auditRounds.add(currentRound)

                    // lightweight version that uses FastCards
                    EstimateFastAudit(
                        topdir = "simulate round $roundIdx",
                        config,
                        currentRound.roundIdx,
                        currentRound.contestRounds,
                        pools,
                        styles,
                        simManager.samplingCards(),
                        simManager.batchMap,
                    ).run()
                }
            }

            val roundNmvrs = mutableListOf<Int>()
            auditRounds.forEach { roundNmvrs.add(it.newmvrs) }

            val riskTargeted = mutableListOf<Double>()
            val stati = mutableMapOf<TestH0Status, Int>()

            val (allRounds, nmvrs) = contestRounds()
            allRounds.values.forEach { contestRound ->
                val accum = stati.getOrDefault(contestRound.status, 0)
                stati[contestRound.status] = accum + 1
                val risk: Double = contestRound.assertionRounds.maxOf { it.auditResult?.pmin ?: 0.0 }
                if (contestRound.targeted) riskTargeted.add(risk)
            }

            val riskUntargeted = mutableMapOf<Int, Double>()
            firstRound.contestRounds.forEach { contestRound ->
                if (!contestRound.targeted) {
                    val risk: Double = contestRound.assertionRounds.maxOf { it.auditResult?.pmin ?: 0.0 }
                    riskUntargeted[contestRound.id] = risk
                }
            }

            val sumSq = riskUntargeted.values.sumOf { it * it }
            val rmsRisk = sqrt(sumSq / riskUntargeted.size)

            if (show) {
                println("\ntotal mvrs = $nmvrs")
                stati.toSortedMap().forEach { println(it) }
                println()
                println("targeted risk > riskLimit")
                println(riskTargeted.sorted())
                println()
            }
            if (showTime) println("trial $trial took $stopwatch")

            return AuditResult(trial, roundNmvrs, rmsRisk, riskUntargeted)
        }

        fun contestRounds(successOnly: Boolean = false): Pair<Map<Int, ContestRound>, Int> {
            val contestsMap = mutableMapOf<Int, ContestRound>() // Map<id, round>, nmvrs
            var nmvrs = 0
            auditRounds.forEach { auditRound ->
                auditRound.contestRounds.forEach { contestRound ->
                    if (!successOnly || contestRound.status.success)
                        contestsMap[contestRound.id] = contestRound
                }
                nmvrs += auditRound.newmvrs
            }
            return Pair(contestsMap, nmvrs)
        }
    }

    data class AuditResult(val trial: Int, val roundMvrs: List<Int>, val rmsRisk: Double, val riskUntargeted: Map<Int, Double>) // , val riskUntargeted: Welford)

    companion object {
        private val logger = KotlinLogging.logger("SimElection")
        private val show = false
        private val showTime = false
    }

}