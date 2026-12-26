package org.cryptobiotic.rlauxe.co.simulate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.core.CvrIF
import org.cryptobiotic.rlauxe.co.state.replaceVotes
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.persist.bin.FastSamplingCard
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.roundUp
import org.cryptobiotic.rlauxe.workflow.AuditRound
import org.cryptobiotic.rlauxe.workflow.MvrManager
import kotlin.collections.mutableListOf
import kotlin.random.Random

private val logger = KotlinLogging.logger("SimMvrManager")

// TODO Can only be used for CLCA; possibly switch to using Vunder??
class SimMvrManager(val auditRecord: AuditRecord,
                    val auditRounds: List<AuditRound>,
                    fastCardsIter: CloseableIterator<SamplingCardIF>,
                    infos: List<ContestInfo>,
                    val countyPools: List<CountyPools>,
                    val errorRate: Double?): MvrManager {

    val topdir = auditRecord.topdir
    val fastCards = mutableListOf<SamplingCardIF>()
    var batchMap: Map<String, VunderBatches>
    val contestCandIds = infos.associate { it.id to it.candidateIds.toIntArray() }
    val everyNth = if (errorRate != null) roundUp(1.0 / errorRate) else 0
    val random = Random.Default

    val previousPairs = mutableListOf<Pair<CvrIF, AuditableCard>>()

    override fun styles() = styles
    val styles by lazy { auditRecord.readCardStyles() }

    override fun sortedManifest() = sortedManifest
    val sortedManifest by lazy { auditRecord.readSortedManifest(styles) }

    override fun pools() = auditRecord.readCardPools() // could test if batches are cardPools
    override fun countyAcPools() = auditRecord.readCountyCardPools(styles)
    override fun countyCvrPools() = auditRecord.readCountyCvrPools(styles)

    init {
        fastCardsIter.forEach { fastCards.add(it) }
        batchMap = makeVunders()
    }

    // each county gets a VunderPool that holds the county contest vote totals
    fun makeVunders(): Map<String, VunderBatches> {
        val vunderBatches = countyPools.map { countyPool ->
            val vunders = countyPool.contestTabs.mapValues {
                it.value.votesAndUndervotes(null, it.value.ncards(), true)
            }
            val onePool = VunderPool(vunders, Pair(countyPool.countyName, countyPool.countyPoolId), true)
            VunderBatches(countyPool.countyName, countyPool.styles, onePool)
        }
        return vunderBatches.associateBy { it.name }
    }

    fun permute() {
        fastCards.shuffle()
        previousPairs.clear()
        batchMap = makeVunders() // start over
    }

    override fun samplingCards(): CloseableIterable<SamplingCardIF> = CloseableIterable { fastCards.iterator() }

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>> {
        val auditRound = auditRounds[round-1]
        val sampledCards = findSamples(auditRound.samplePrns)

        val result = mutableListOf<Pair<CvrIF, AuditableCard>>()
        sampledCards.forEach { fastCard ->
            val style = fastCard.style
            val county = style.id().first
            val vunderBatch = batchMap[county]
            if (vunderBatch == null) throw RuntimeException("Cant fint $county in vunderBatches")

            // convert to auditableCard
            //         fun empty(id: String, phantom: Boolean, styleId: Pair<String, Int>): AuditableCard {
            val card = AuditableCard.empty("huey-dewey-louie", false, style.id())
            val cvr = vunderBatch.simulatePooledCard(card)
            cvr.setStyle(style)

            // optional fuzz see cardToMvrTransformer
            val mvr = if (errorRate != null) flipChoices(cvr) else cvr
            result.add(Pair(mvr, cvr))
        }
        previousPairs.addAll(result)
        return result
    }

    override fun writeMvrsForRound(round: Int): Int {
        TODO("Not yet implemented")
    }

    fun findSamples(samplePrns: List<Long>): List<FastSamplingCard> {
        val result = mutableListOf<FastSamplingCard>()
        val cardIter = fastCards.iterator()
        samplePrns.forEach { sampleNum ->
            while (cardIter.hasNext()) {
                val card = cardIter.next() as FastSamplingCard
                if (card.prn() == sampleNum) {
                    result.add(card)
                    break
                }
            }
        }

        require(result.size == samplePrns.size) { "findSamples ${result.size} != ${samplePrns.size}" }
        return result
    }

    fun flipChoices(org: AuditableCard): AuditableCard {
        var changed = false
        val votes = org.contestIds.map { id ->
            val candIds = contestCandIds[id]!!
            // I think if there are multiple winners, we just change to a single winner, and so get an error (?).
            if (candIds.size > 1 && random.nextInt(everyNth) == 0) {
                changed = true
                val choiceIdx = random.nextInt(candIds.size) // the index of the random choice
                var newVotes = intArrayOf(candIds[choiceIdx]) // the cand id of the new choice
                if (newVotes.contentEquals(org.votes(id)!!)) newVotes = intArrayOf() // if equals old vote, change to undervote
                Pair(id, newVotes)
            } else {
                Pair(id, org.votes(id)!!)
            }
        }
        return if (!changed) org else org.replaceVotes(votes.toMap())
    }
}