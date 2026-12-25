package org.cryptobiotic.rlauxe.co.simulate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.SamplingCardIF
import org.cryptobiotic.rlauxe.estimate.EstimateAudit
import org.cryptobiotic.rlauxe.estimate.EstimateFastAudit
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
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
import org.cryptobiotic.rlauxe.workflow.PersistedWorkflow
import org.cryptobiotic.rlauxe.workflow.runClcaAuditRound

class SimElection(topdir: String) {
    val auditRecord = CountyAuditRecord.readFrom(topdir)!!
    val contestsUA = auditRecord.contests
    val config: Config
    val cardStyles = auditRecord.readCardStyles()
    val cardPools = auditRecord.readCardPools()
    // val fastIter: CloseableIterable<SamplingCardIF>

    val simManager: SimMvrManager
    val auditRounds = mutableListOf<AuditRound>()

    init {
        config = Config.changeAuditType(auditRecord.config, AuditType.CLCA)

        val fastIteratorOrNull: CloseableIterable<SamplingCardIF>? = auditRecord.readFastSamplingCards(cardStyles)
        if (fastIteratorOrNull == null) throw RuntimeException("no FastSamplingCards")
        val fastIter = fastIteratorOrNull

        val countyPools = auditRecord.readCountyCardPools(cardStyles)
        if (countyPools == null) throw RuntimeException("no countyPools")

        val countyBatches = countyPools.map { countyPool ->
            val vunders = countyPool.contestTabs.mapValues {
                it.value.votesAndUndervotes(null, it.value.ncards(), true)
            }
            val onePool = VunderPool(vunders, Pair(countyPool.countyName, countyPool.countyPoolId), true)
            VunderBatches(countyPool.countyName, countyPool.styles, onePool)
        }

        val infos = contestsUA.map { it.contest.info() }
        val errorRate = config.round.simulation.errorRate
        simManager = SimMvrManager(auditRecord, auditRounds, fastIter.iterator(), infos, countyBatches, errorRate)

        // we already have these.....
        // Vunder: CreateCardIteratorForCountyPools(val countyPool: CountyPools, val startCardno: Int) : Iterator<AuditableCard> {
        // AuditRecord:    override fun readFastSamplingCards(styles: List<StyleIF>): CloseableIterable<SamplingCardIF>? {

        // CorlaStateElection.cardToMvrTransformer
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

    fun simulate(start: Boolean = false) {
        val stopwatch = Stopwatch()

        var roundIdx = 1
        val previousSamples = emptySet<Long>()

        val firstRound = if (start) {
            val workflow = PersistedWorkflow(auditRecord)
            val mvrManager = workflow.mvrManager()

            // first time, create the round
            val contestRounds = contestsUA
                .filter { it.preAuditStatus == TestH0Status.InProgress }
                .map { ContestRound(it, roundIdx) }
            val auditRound = AuditRound(roundIdx, contestRounds = contestRounds, samplePrns = emptyList())
            val estimate = EstimateAudit(
                topdir = mvrManager.topdir(),
                config,
                auditRound.roundIdx,
                auditRound.contestRounds,
                mvrManager.pools(),
                mvrManager.styles(),
                mvrManager.sortedManifest(), // wants a sorted manifest ....
                // contestOnly = onlyTask?.contestId,
            )
            estimate.run()
            auditRound
        } else {
            // just use the first round; already prepped
            auditRecord.rounds.first()
        }
        auditRounds.add(firstRound)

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
            println("auditRound = ${currentRound}")
            println("took ${roundStopwatch}")

            if (!complete) {
                currentRound = currentRound.createNextRound() // !targeted dont go on
                roundIdx++
                auditRounds.add(currentRound)

                // lightweight version that uses FastCards
                val estimate = EstimateFastAudit(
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

        val riskTargeted = mutableListOf<Double>()
        val riskUnTargeted = mutableListOf<Double>()
        val stati = mutableMapOf< TestH0Status, Int>()

        val (contestRounds, nmvrs) = contestRounds()
        contestRounds.values.forEach { contestRound ->
            val accum = stati.getOrDefault(contestRound.status, 0)
            stati[contestRound.status] = accum + 1
            val risk: Double = contestRound.assertionRounds.maxOf { it.auditResult?.pmin ?: 0.0 }
            if (contestRound.status == TestH0Status.LimitReached) {
                if (contestRound.targeted) riskTargeted.add(risk) else riskUnTargeted.add(risk)
            }
        }
        println("\ntotal mvrs = $nmvrs")
        stati.toSortedMap().forEach { println(it) }

        println()
        println("targeted risk > riskLimit")
        println(riskTargeted.sorted())
        println()
        println("untargeted risk")
        val welford = Welford()
        riskUnTargeted.forEach { welford.update(it)}
        println(welford)
        println(riskUnTargeted.sorted())
        println(showDecilesShort(riskUnTargeted))
        println("\ntook $stopwatch")
    }

    companion object {
        private val logger = KotlinLogging.logger("SimElection")
    }

}