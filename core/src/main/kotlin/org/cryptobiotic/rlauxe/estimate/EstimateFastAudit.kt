package org.cryptobiotic.rlauxe.estimate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.betting.estSampleSizeStandardBet
import org.cryptobiotic.rlauxe.util.ConcurrentTask
import org.cryptobiotic.rlauxe.util.ConcurrentTaskRunner
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.roundUp
import org.cryptobiotic.rlauxe.persist.bin.FastSamplingCard
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.Quantiles.percentiles
import kotlin.Int
import kotlin.use

private val logger = KotlinLogging.logger("EstimateFastAudit")
private val showWork = false

// estimator of samples needed. Closely mimic a real audit with betting strategy.
// puts estimation results into the contestRound.
// this just runs until risk limit is satisfied, doesnt look at "samples wanted"

// TODO  round > 1 we want to incorporate the measured errors from previous rounds
//   cant use vunderPool to do so, that only uses fuzz
//   just change the assortValue randomly p percent of the time? can do the same for clca. (??)

// see SimElection; only for CLCA
class EstimateFastAudit(
    val topdir: String, // for debug messages
    val config: Config,
    val roundIdx: Int,
    val contests: List<ContestRound>,
    val pools: List<CardPool>?,
    val styles: List<StyleIF>?,
    val sortedManifest: CloseableIterable<SamplingCardIF>,
    val batchMap: Map<String, VunderBatches>,
    val nthreads: Int? = null,
) {
    val auditType = config.auditType

    // return contestId -> List<nmvrs>, ie distribution of estimated nmvrs. dist size controlled by config.round.simulation.nsimTrials
    fun run(): Map<Int, List<Int>> {
        val contestsToAudit = contests.filter { !it.done && it.included } // only use include?? but for first round, all have estimates...

        if (contestsToAudit.isEmpty())
            return emptyMap()

        val stopwatch = Stopwatch()
        val tasks = mutableListOf<FastAuditTrialTask>()

        // TODO use errors for the simulations to get variance

        // each trial is running all the contests in the round (but only the minAssertion)
        // for OneAudit, cvr == mvr and the variation comes from which pool it comes from ??
        val ntrials = if (auditType.isClca()) 1 else config.round.simulation.nsimTrials
        repeat(ntrials) { run ->
            // each trial gets their own card iterator
            tasks.add(FastAuditTrialTask(topdir, roundIdx, run+1, config, contestsToAudit, pools, styles, sortedManifest.iterator(), batchMap))
        }

        val trialResults: List<List<AssertionTrialIF>> = ConcurrentTaskRunner<List<AssertionTrialIF>>().run(tasks, nthreads)

        // transfer info to trackerResults
        val trackerResults = mutableMapOf<Int, MutableList<AssertionTrialIF>>() // contestId -> list(trial)
        contestsToAudit.forEach { trackerResults[it.id] = mutableListOf() }
        trialResults.forEach { result ->
            result.forEach { trackerResults[it.contest().id]!!.add(it) }
        }

        // transfer info to contestRound and minAssertion
        for (contestRound in contestsToAudit) {
            val contestResults: List<AssertionTrialIF> = trackerResults[contestRound.id]!!.filter { !it.wantsMore() }
            if (contestResults.isEmpty()) {
                trackerResults[contestRound.id]!!.forEach {
                    if (it.wantsMore())
                        logger.warn{"wantsMore: $it" }
                }
                continue
            }

            // seems like this should take into account the number of new mvrs wanted.
            // high pct when small, conservative when large ??
            // hard to get a one-size-fits-all. could try letting user have more control....
            val pct = config.round.simulation.percentile(roundIdx) // this is an integer

            val distribution: List<Int> = contestResults.map { it.nmvrs() }.sorted()
            val newMvrs = if (distribution.isEmpty()) 0 else
                roundUp(percentiles().index(pct).compute(*distribution.toIntArray()))

            // TODO only estimating minAssertion; is that ok ?
            //   minAssertion can change when some assertions succeed in previous rounds

            // which trial is closest to nmvrs?
            val useTrial = findClosestTrial(contestResults, newMvrs)
            val useAssertionRound = useTrial.assertionRound()

            val prevNmrs = useAssertionRound.prevAssertionRound?.auditResult?.samplesUsed ?: 0
            val estMvrs = prevNmrs + newMvrs

            contestRound.estMvrs = estMvrs
            contestRound.estNewMvrs = newMvrs

            useAssertionRound.estMvrs = estMvrs
            useAssertionRound.estNewMvrs = newMvrs

            // TODO defer this calculation I think; remnant of experiment
            val calcNewMvrsNeeded = if (auditType.isPolling()) 0 else useAssertionRound.calcNewMvrsNeeded(contestRound.contestUA, config)

            val estimationResult = EstimationRoundResult(
                roundIdx,
                "EstimateAudit",
                calcNewMvrsNeeded = calcNewMvrsNeeded,
                startingTestStatistic = useTrial.startingTestStatistic(), // TODO
                startingErrorRates = emptyMap(), // TODO capture nphantoms ?
                estimatedDistribution = distribution,
                lastIndex = useTrial.maxIndex(), // why?
                percentile = pct,
                ntrials = ntrials,
                simNewMvrsNeeded = newMvrs,
                simMvrsNeeded = estMvrs,
            )
            useAssertionRound.estimationResult = estimationResult

            val fakeEst = estimationResult.copy(
                strategy = "estSamples",
                estimatedDistribution=emptyList(),
            )

            // attach estimationResult to all the other assertions still to be done
            // TODO kludge
            contestRound.assertionRounds.filter { it != useAssertionRound }.forEach { round ->
                val noerror = round.assertion.assorter.noerror()
                // val nomargin = 2.0 * noerror - 1.0
                // fun estSampleSize(Npop: Int, bet:Double, margin: Double, upper: Double, alpha: Double): Int {
                val estMvrs = estSampleSizeStandardBet(contestRound.contestUA.Npop, noerror, config.creation.riskLimit)
                val prevNmrs = round.prevAssertionRound?.auditResult?.samplesUsed ?: 0
                val newMvrs = estMvrs - prevNmrs
                round.estMvrs = estMvrs
                round.estNewMvrs = newMvrs
                round.estimationResult = fakeEst.copy(simNewMvrsNeeded=newMvrs, simMvrsNeeded=estMvrs)
            }

            if (showWork) println("  ${contestRound.id} quantile = $pct uses $newMvrs from ${distribution} lastIndex= ${useTrial.maxIndex()}")
        }
        logger.debug { "EstimateAudit ntrials=${ntrials} ncontests=${contestsToAudit.size} took $stopwatch" }

        // return contestId -> List<nmvrs>, ie distibution of estimated nmvrs
        return trackerResults.mapValues { it.value.map{ it.nmvrs() } }
    }
}

// 1 trial, all contests
class FastAuditTrialTask(
    val topdir: String,
    val roundIdx: Int,
    val run: Int,
    val config: Config,
    val contestsToAudit: List<ContestRound>,
    val pools: List<CardPool>?,
    val styles: List<StyleIF>?,
    val cardIterator: CloseableIterator<SamplingCardIF>,
    val batchMap: Map<String, VunderBatches>
) : ConcurrentTask<List<AssertionTrialIF>> {

    override fun name() = "roundIdx $roundIdx Run $run"

    override fun run(): List<AssertionTrialIF> {
        val stopwatch = Stopwatch()
        val simMvrs = mutableListOf<AuditableCard>()
        logger.debug { "roundIdx $roundIdx $run starting" }

        // TODO use VunderPoolsFuzzer when cvrsContainUndervotes = false
        // used for OA and Polling; different simulated pool data each run; TODO could use VunderPoolsFuzzer
        // TODO here is where we need the card.batch to point to the pool, not the batch. maybe dont write the batch if there are pools
        // used for OneAudit and Pools; given the manifest card, simulate an mvr from that pool whose vote distribution matches the pool total
        // this is what creates the variance in the distribution...
        // for CLCA, no need for multiple simulations if you dont have any apriori errors; but on rounds > 1, may have errors from previous rounds
        val vunderPools = if (pools != null && !config.isClca) VunderPools(pools) else null

        // Polling without pools, generate one VunderPool based on contest totals
        val onePool = if (vunderPools == null && config.isPolling)
            VunderPool.fromContests(contestsToAudit.map { it.contestUA }, Pair("",42)) else null // TODO

        // Use Batches if available
        val vunderBatches = if (onePool != null && styles != null && config.election.pollingMode?.withBatches() == true)
            VunderBatches(name(), styles, onePool) else null

        val contestTrials: List<AssertionTrialIF> = contestsToAudit.map {
            val riskLimit = it.auditorWantRisk ?: config.creation.riskLimit
            if (config.isPolling) ContestPollingTrial(run, riskLimit, config.round.pollingConfig!!, it.contestUA, it.minAssertion()!!)
            else ContestClcaTrial(run, riskLimit, config.sampleLimit, config.round.clcaConfig!!, config.isOA, it.contestUA, it.minAssertion()!!)
        }

        var cardSortedIndex = 1 // 1 based
        var countEstimatedCards = 0
        var countPoolCards = 0
        cardIterator.use { sortedCardIter ->
            while (sortedCardIter.hasNext()) {
                // does any contest need more cards ?
                if (!contestTrials.any { it.wantsMore() })
                    break

                // get the next card in sorted order
                val fastCard = sortedCardIter.next() as FastSamplingCard
                val style = fastCard.style
                val county = style.id().first
                val vunderBatch = batchMap[county]
                if (vunderBatch == null) throw RuntimeException("Cant fint $county in vunderBatches")
                val emptyCard = AuditableCard.empty("huey-dewey-louie", false, style.id())

                val card = vunderBatch.simulatePooledCard(emptyCard)
                card.setStyle(style)

                // on-the-fly simulation of mvrs: pretty cool
                val mvr = when  {
                    (card.poolId() != null && vunderPools != null) -> vunderPools.simulatePooledCard(card)
                    (vunderBatches != null) -> vunderBatches.simulatePooledCard(card)
                    (onePool != null) -> onePool.simulatePooledCard(card)
                    else -> card
                }
                // feeding all the contests at once
                var include = false
                contestTrials.filter{ it.wantsMore() }.forEach { contestTrial ->
                    // does this contest want this card ?
                    if (card.hasContest(contestTrial.contest().id) && !contestTrial.skip()) { // only calls skip if card.hasContest
                        include = true
                        contestTrial.addCard(mvr, card, cardSortedIndex)
                    }
                }

                if (include) {
                    // sampledCards.add(card)
                    countEstimatedCards++
                    if (card.poolId() != null) countPoolCards++
                }
                cardSortedIndex++

                if (showWork) {
                    if (cardSortedIndex % 1000 == 0)
                        print(" $cardSortedIndex")
                    if (cardSortedIndex % 10000 == 0)
                        println()
                }
            }
        }
        logger.debug { "roundIdx $roundIdx $run countEstimatedCards=$countEstimatedCards took $stopwatch" }
        return contestTrials
    }
}