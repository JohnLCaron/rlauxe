package org.cryptobiotic.rlauxe.workflow

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.audit.CvrIF
import org.cryptobiotic.rlauxe.estimate.makeFuzzedCardsForClca
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.Prng

// used in OneAuditSingleRoundWithDilutedMargin and attacks
class MvrManagerFromManifest(
    cardManifest: List<AuditableCard>,
    mvrs: List<AuditableCard>,
    val infoList: List<ContestInfo>,
    prng: Prng,
    val simFuzzPct: Double?,
    val pools: List<CardPool>? = null,
) : MvrManager {

    private var mvrsRound: List<AuditableCard> = emptyList()
    val sortedCards: List<AuditableCard>
    val sortedMvrs: List<AuditableCard>

    init {
        require(cardManifest.size == mvrs.size)

        val pairs = cardManifest.zip(mvrs)
        val cardsWithPrn = mutableListOf<Pair<AuditableCard, AuditableCard>>()
        pairs.forEach { cardsWithPrn.add(Pair(it.first.copy(prn=prng.next()), it.second)) }
        val sortedPairs = cardsWithPrn.sortedBy { it.first.prn() }
        sortedCards = sortedPairs.map { it.first }
        sortedMvrs = sortedPairs.map { it.second }
    }

    override fun sortedManifest() : SortedManifest {
        return SortedManifest.createFromAList(sortedCards)
    }

    override fun pools() = pools
    override fun styles() = pools

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>>  {
        if (mvrsRound.isEmpty()) {  // for SingleRoundAudit.
            val sampledMvrs = if (simFuzzPct == null) {
                sortedMvrs // use the mvrs as they are - ie, no errors
            } else {
                makeFuzzedCardsForClca(infoList, sortedMvrs, simFuzzPct)
            }
            return sampledMvrs.map{ it }.zip(sortedCards.map{ it })
        }

        val sampleNumbers = mvrsRound.map { it.prn() }
        val sampledCvrs = findSamples(sampleNumbers, Closer(sortedCards.iterator()))

        // prove that sampledCvrs correspond to mvrs
        require(sampledCvrs.size == mvrsRound.size)
        val cvruaPairs: List<Pair<AuditableCard, AuditableCard>> = mvrsRound.zip(sampledCvrs)
        cvruaPairs.forEach { (mvr, cvr) ->
            require(mvr.location() == cvr.location())
            require(mvr.index ()== cvr.index())
            require(mvr.prn() == cvr.prn())
        }

        return mvrsRound.zip(sampledCvrs)
    }

    override fun writeMvrsForRound(round: Int): Int {
        TODO("Not yet implemented")
    }

}
