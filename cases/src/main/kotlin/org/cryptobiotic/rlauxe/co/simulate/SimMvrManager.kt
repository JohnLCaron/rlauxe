package org.cryptobiotic.rlauxe.co.simulate

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.core.CvrIF
import org.cryptobiotic.rlauxe.estimate.SimulateErrors
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.persist.bin.FastSamplingCard
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.workflow.AuditRound
import org.cryptobiotic.rlauxe.workflow.AuditManager
import org.cryptobiotic.rlauxe.workflow.MvrManager
import kotlin.collections.mutableListOf

private val logger = KotlinLogging.logger("SimMvrManager")

class SimMvrManager(
    manager: AuditManager,
    val auditRounds: List<AuditRound>, // needded ??
    val flipper: SimulateErrors,
    fastCards: List<SamplingCardIF>,
    val errorRate: Double?
) : MvrManager {

    val topdir = manager.topdir()
    var simfastCards: List<SamplingCardIF>

    val countyTabulations = manager.countyTabulations()!!
    var batchMap: Map<String, VunderBatches>
    val previousPairs = mutableListOf<Pair<CvrIF, AuditableCard>>() // needed ??

    fun samplingCards(): CloseableIterable<SamplingCardIF> = CloseableIterable { simfastCards.iterator() }

    init {
        simfastCards = fastCards.shuffled()
        batchMap = makeVunders()
    }

    // each county gets a VunderPool that holds the county contest vote totals
    fun makeVunders(): Map<String, VunderBatches> {
        val vunderBatches = countyTabulations.map { countyPool ->
            val vunders = countyPool.contestTabs.mapValues {
                it.value.votesAndUndervotes(null, it.value.ncards(), true)
            }
            val onePool = VunderPool(vunders, Pair(countyPool.countyName, countyPool.countyPoolsId), true)
            VunderBatches(countyPool.countyName, countyPool.styles, onePool)
        }
        return vunderBatches.associateBy { it.name }
    }

    // not needed ??
    fun permute() {
        simfastCards = simfastCards.shuffled()
        previousPairs.clear()
        batchMap = makeVunders() // start over
    }

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>> {
        val auditRound = auditRounds[round - 1]
        val sampledCards = findSamples(auditRound.samplePrns)

        val result = mutableListOf<Pair<CvrIF, AuditableCard>>()
        sampledCards.forEach { fastCard ->
            val style = fastCard.style
            val county = style.countyId().first
            val vunderBatch = batchMap[county]
            if (vunderBatch == null) throw RuntimeException("Cant fint $county in vunderBatches")

            // convert to auditableCard
            //         fun empty(id: String, phantom: Boolean, styleId: Pair<String, Int>): AuditableCard {
            val card = AuditableCard.empty("huey-dewey-louie", false, style.countyId())
            val cvr = vunderBatch.simulatePooledCard(card)
            cvr.setStyle(style)

            // optional fuzz see cardToMvrTransformer
            val mvr = if (errorRate != null) flipper.flipChoices(cvr) else cvr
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
        val cardIter = simfastCards.iterator()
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

}