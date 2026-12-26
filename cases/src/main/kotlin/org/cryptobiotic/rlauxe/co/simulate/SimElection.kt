package org.cryptobiotic.rlauxe.co.simulate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.SamplingCardIF
import org.cryptobiotic.rlauxe.estimate.EstimateFastAudit
import org.cryptobiotic.rlauxe.estimate.removeContestsAndSample
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.util.CloseableIterable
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

class SimElection(val topdir: String, errorRate: Double?) {
    val auditRecord = CountyAuditRecord.readFrom(topdir)!!
    val contestsUAs = auditRecord.contests
    val config: Config
    val cardStyles = auditRecord.readCardStyles()
    val cardPools = auditRecord.readCardPools()

    val simManager: SimMvrManager
    val auditRounds = mutableListOf<AuditRound>()

    init {
        println("-----------------------------------------------------\nerrorRate = $errorRate")
        config = Config.changeAuditType(auditRecord.config, AuditType.CLCA)

        val fastIteratorOrNull: CloseableIterable<SamplingCardIF>? = auditRecord.readFastSamplingCards(cardStyles)
        if (fastIteratorOrNull == null) throw RuntimeException("no FastSamplingCards")
        val fastIter = fastIteratorOrNull

        val countyPools = auditRecord.readCountyCardPools(cardStyles)
        if (countyPools == null) throw RuntimeException("no countyPools")

        val infos = contestsUAs.map { it.contest.info() }
        // val errorRate = config.round.simulation.errorRate
        simManager = SimMvrManager(auditRecord, auditRounds, fastIter.iterator(), infos, countyPools, errorRate)

        // we already have these.....
        // Vunder: CreateCardIteratorForCountyPools(val countyPool: CountyPools, val startCardno: Int) : Iterator<AuditableCard> {
        // AuditRecord:    override fun readFastSamplingCards(styles: List<StyleIF>): CloseableIterable<SamplingCardIF>? {

        // CorlaStateElection.cardToMvrTransformer
    }

    fun run(ntrials: Int): List<AuditResult>  {
        val stopwatch = Stopwatch()
        val results = mutableListOf<AuditResult>()
        repeat(ntrials) {
            simManager.permute()
            auditRounds.clear()
            results.add(simulateAudit())
        }
        println("took $stopwatch for $ntrials trials")
        return results
    }

    fun simulateAudit(): AuditResult {
        val stopwatch = Stopwatch()

        var roundIdx = 1
        val previousSamples = emptySet<Long>()

        // cant reuse auditRecord;  we are changing something in it
        val localAuditRecord = CountyAuditRecord.readFrom(topdir)!!
        val firstRound = localAuditRecord.rounds.first()
        auditRounds.add(firstRound)

        // restimate need based on the currrent permutation
        val estimate = EstimateFastAudit(
            topdir = "simulate round $roundIdx",
            config,
            firstRound.roundIdx,
            firstRound.contestRounds,
            cardPools,
            cardStyles,
            simManager.samplingCards(),
            simManager.batchMap,
        )
        val need: Map<Int, List<Int>> = estimate.run()
        // need.toSortedMap().forEach { println(it) }

        var currentRound = firstRound
        var complete = false

        while (!complete) {
            val roundStopwatch = Stopwatch()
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
                    cardPools,
                    cardStyles,
                    simManager.samplingCards(),
                    simManager.batchMap,
                ).run()
            }
        }

        val roundNmvrs = mutableListOf<Int>()
        auditRounds.forEach{ roundNmvrs.add(it.newmvrs)}

        val riskTargeted = mutableListOf<Double>()
        val riskUntargeted = mutableListOf<Double>()
        val stati = mutableMapOf< TestH0Status, Int>()

        val (allRounds, nmvrs) = contestRounds()
        allRounds.values.forEach { contestRound ->
            val accum = stati.getOrDefault(contestRound.status, 0)
            stati[contestRound.status] = accum + 1
            val risk: Double = contestRound.assertionRounds.maxOf { it.auditResult?.pmin ?: 0.0 }
            // if (contestRound.status == TestH0Status.LimitReached) {
                if (contestRound.targeted) riskTargeted.add(risk) else riskUntargeted.add(risk)
            // }
        }

        val sumSq = riskUntargeted.sumOf { it * it }
        val rmsRisk = sqrt( sumSq / riskUntargeted.size )

        if (show) {
            println("\ntotal mvrs = $nmvrs")
            stati.toSortedMap().forEach { println(it) }
            println()
            println("targeted risk > riskLimit")
            println(riskTargeted.sorted())
            println()
            println("untargeted risk")
            val welford = Welford()
            riskUntargeted.forEach { welford.update(it) }
            println(welford)
            println(riskUntargeted.sorted())
            println(showDecilesShort(riskUntargeted))
        }
        // println("one simulation took $stopwatch")

        return AuditResult(roundNmvrs, rmsRisk)
    }

    data class AuditResult(val roundMvrs: List<Int>, val rmsRisk: Double) // val riskUntargeted: Map<Int, Double>) // , val riskUntargeted: Welford)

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

    companion object {
        private val logger = KotlinLogging.logger("SimElection")
        private val show = false
    }

}