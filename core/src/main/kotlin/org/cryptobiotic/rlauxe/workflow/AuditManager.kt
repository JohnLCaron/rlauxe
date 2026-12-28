package org.cryptobiotic.rlauxe.workflow

import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.core.CvrIF
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.CloseableIterator

interface AuditManager {
    fun sortedManifest(): SortedManifest // TODO
    fun pools(): List<CardPool>?
    fun styles(): List<StyleIF>

    fun countyTabulations(): List<CountyTabulation>? = null
    fun countyCvrTabulations(): List<CountyTabulation>? = null

    // fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>>  // Pair(mvr, cvr)
    // fun writeMvrsForRound(round: Int): Int
    fun topdir() = "none"

    fun cardIterable(): CloseableIterable<AuditableCard> = sortedManifest().cardIterable
    fun samplingCards(): CloseableIterable<SamplingCardIF> = sortedManifest().cardIterable

    fun makeVunders(): Map<String, VunderBatches> = emptyMap()
}

interface MvrManager {
    fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>>  // Pair(mvr, cvr)
    fun writeMvrsForRound(round: Int): Int
}

// when the MvrManager supplies the audited mvrs, its a test
interface MvrManagerTestIF : MvrManager {
    // calling this sets the internal state used by makeMvrCardPairsForRound()
    fun setMvrsBySampleNumber(sampleNumbers: List<Long>, round: Int): List<AuditableCard>
}

////////////////////////////////////////////////////////////

// TODO add ErrorMessages ?
// Iterate through sortedCards to find the AuditableCard that match the samplePrns
// samplePrns must be in the same order as sortedCards
// Note this iterates through sortedCards only until all samplePrns have been found
fun findSamples(samplePrns: List<Long>, sortedCards: CloseableIterator<AuditableCard>): List<AuditableCard> {
    val result = mutableListOf<AuditableCard>()
    sortedCards.use { cardIter ->
        samplePrns.forEach { sampleNum ->
            while (cardIter.hasNext()) {
                val card = cardIter.next()
                if (card.prn() == sampleNum) {
                    result.add(card)
                    break
                }
            }
        }
    }
    require(result.size == samplePrns.size) { "findSamples ${result.size} != ${samplePrns.size}" }
    return result
}