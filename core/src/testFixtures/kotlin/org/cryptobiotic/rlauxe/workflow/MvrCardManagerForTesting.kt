package org.cryptobiotic.rlauxe.workflow

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.Prng

private val logger = KotlinLogging.logger("MvrManagerForTesting")

// simulated cvrs, mvrs for testing are sorted and kept here in memory
// not persistent; no AuditRecord
class MvrCardManagerForTesting(
    cvrs: List<AuditableCard>,
    mvrs: List<AuditableCard>,
    prng: Prng,
    val pools: List<CardPool>? = null,
) : AuditManager, MvrManagerTestIF {

    val sortedCards: List<AuditableCard>
    val sortedMvrs: List<AuditableCard> // the mvrs in the same order as the sorted cards
    private var mvrsForRound: List<AuditableCard> = emptyList()

    init {
        // the order of the sortedCards cannot be changed once set.
        sortedCards = cvrs.mapIndexed { idx, it -> it.copy(index=idx, prn=prng.next()) }.sortedBy { it.prn }
        sortedMvrs = sortedCards.map { mvrs[it.index].copy(index=it.index, prn=it.prn) }
    }

    override fun pools() = pools
    override fun styles() = pools ?: emptyList()

    override fun cardManifest() = CloseableIterable { sortedCards.iterator() }
    override fun samplingCards()  = CloseableIterable { sortedCards.iterator() }

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>> {
        if (mvrsForRound.isEmpty()) {
            return sortedMvrs.zip(sortedCards) // all of em, for SingleRoundAudit
        }

        val sampleNumbers = mvrsForRound.map { it.prn() }
        val sampledCvrs = findSamples(sampleNumbers, Closer(sortedCards.iterator()))

        // prove that sampledCvrs correspond to mvrs
        require(sampledCvrs.size == mvrsForRound.size)
        val cvruaPairs: List<Pair<AuditableCard, AuditableCard>> = mvrsForRound.zip(sampledCvrs)
        cvruaPairs.forEach { (mvr, cvr) ->
            require(mvr.location() == cvr.location())
            require(mvr.index() == cvr.index())
            require(mvr.prn() == cvr.prn())
        }
        return mvrsForRound.zip(sampledCvrs)
    }

    override fun writeMvrsForRound(round: Int): Int {
        TODO("Not yet implemented")
    }

    // MvrManagerTestIF
    override fun setMvrsBySampleNumber(sampleNumbers: List<Long>, round: Int): List<AuditableCard> {
        val sampledMvrs = findSamples(sampleNumbers, Closer(sortedMvrs.iterator()))
        require(sampledMvrs.size == sampleNumbers.size)

        // debugging sanity check
        var lastRN = 0L
        sampledMvrs.forEach { mvr ->
            require(mvr.prn() > lastRN)
            lastRN = mvr.prn()
        }

        mvrsForRound = sampledMvrs
        return sampledMvrs
    }

    override fun toString(): String {
        return "MvrManagerForTesting(pools=${pools?.size}, sortedCards=${sortedCards.size}, sortedMvrs=${sortedMvrs.size}, mvrsRound=${mvrsForRound.size})"
    }
}