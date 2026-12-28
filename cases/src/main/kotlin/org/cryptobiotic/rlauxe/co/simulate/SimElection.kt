package org.cryptobiotic.rlauxe.co.simulate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.CardPool
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.CountyTabulation
import org.cryptobiotic.rlauxe.core.SamplingCardIF
import org.cryptobiotic.rlauxe.estimate.EstimateFastAudit
import org.cryptobiotic.rlauxe.estimate.SimulateErrors
import org.cryptobiotic.rlauxe.estimate.removeContestsAndSample
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.ConcurrentTask
import org.cryptobiotic.rlauxe.util.ConcurrentTaskRunner
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.workflow.AuditRound
import org.cryptobiotic.rlauxe.workflow.AuditType
import org.cryptobiotic.rlauxe.workflow.ClcaAssertionAuditor
import org.cryptobiotic.rlauxe.workflow.Config
import org.cryptobiotic.rlauxe.workflow.ContestRound
import org.cryptobiotic.rlauxe.workflow.PersistedAuditManager
import org.cryptobiotic.rlauxe.workflow.runClcaAuditRound
import kotlin.math.sqrt

// all the trials for one error rate
class SimElection(val topdir: String, val errorRate: Double?) {
    // val auditRecord = CountyAuditRecord.readFrom(topdir)!!
    val manager = PersistedAuditManager(CountyAuditRecord.readFrom(topdir)!!)
    val contestsUAs = manager.contestsUA
    val cardStyles = manager.styles()
    val cardPools = manager.pools()

    val config: Config
    val fastCards: List<SamplingCardIF>
    val infos: List<ContestInfo>
    val countyPools: List<CountyTabulation>?

    init {
        println("-----------------------------------------------------\nerrorRate = $errorRate")
        config = Config.changeAuditType(manager.config, AuditType.CLCA)

        val fastIter: CloseableIterable<SamplingCardIF> = manager.samplingCards()

        // can we share one set of fastCards, and just have different permutations ??
        fastCards = mutableListOf<SamplingCardIF>()
        fastIter.iterator().forEach { fastCards.add(it) }

        countyPools = manager.countyTabulations()
        if (countyPools == null) throw RuntimeException("no countyPools")

        // sortedManifest = manager.sortedManifest // needed ??
        infos = contestsUAs.map { it.contest.info() }
    }

    fun run(ntrials: Int, nthreads: Int): List<AuditResult>  {
        val stopwatch = Stopwatch()

        val tasks = mutableListOf<SimulationTrialTask>()
        repeat(ntrials) { run ->
            tasks.add(SimulationTrialTask(config, run+1, manager, fastCards, errorRate))
        }

        // run concurrently
        val trialResults: List<AuditResult> = ConcurrentTaskRunner<AuditResult>().run(tasks, nthreads)

        println("took $stopwatch for $ntrials trials")
        return trialResults
    }

    // runs all the rounds of one trial
    class SimulationTrialTask(
        val config: Config,
        val trial: Int,
        val manager: PersistedAuditManager,
        fastCards: List<SamplingCardIF>,
        errorRate: Double?,
    ) : ConcurrentTask<AuditResult> {

        val simManager: SimMvrManager
        val auditRounds = mutableListOf<AuditRound>()

        init {
            val flipper = SimulateErrors(manager.config.round.simulation.errorRate, manager.contestsUA.map { it.contest.info()})
            simManager = SimMvrManager(manager, auditRounds, flipper, fastCards, errorRate)
        }

        override fun name() = "SimulationTask-$trial"

        override fun run(): AuditResult {
            val stopwatch = Stopwatch()

            var roundIdx = 1
            val previousSamples = emptySet<Long>()

            // cant reuse firstRound;  we are changing something in it
            // read first round in from disk for each trial
            val localAuditRecord = CountyAuditRecord.readFrom(manager.topdir())!!
            val firstRound = localAuditRecord.rounds.first()
            auditRounds.add(firstRound)

            // restimate need based on the currrent permutation
            val estimate = EstimateFastAudit(
                topdir = "simulate round $roundIdx",
                config,
                firstRound.roundIdx,
                firstRound.contestRounds,
                manager.pools(),
                manager.styles(),
                simManager.samplingCards(),
                simManager.batchMap,
            )
            val need: Map<Int, List<Int>> = estimate.run()
            // need.toSortedMap().forEach { println(it) }

            var currentRound = firstRound
            var complete = false

            while (!complete) {
                removeContestsAndSample(
                    manager.config.round.sampling,
                    simManager.samplingCards(),
                    currentRound,
                    previousSamples = previousSamples,
                )

                complete = runClcaAuditRound(
                    manager.config, currentRound, simManager, currentRound.roundIdx,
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
                        manager.pools(),
                        manager.styles(),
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