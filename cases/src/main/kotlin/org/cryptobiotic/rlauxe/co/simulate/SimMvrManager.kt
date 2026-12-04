package org.cryptobiotic.rlauxe.co.simulate

import org.cryptobiotic.rlauxe.workflow.MvrManagerTestIF
import org.cryptobiotic.rlauxe.workflow.PersistedMvrManager
import org.cryptobiotic.rlauxe.workflow.findSamples
import kotlin.collections.plus

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.*
import org.cryptobiotic.rlauxe.co.auditcenter.MvrComparison
import org.cryptobiotic.rlauxe.co.input.MvrComparisons
import org.cryptobiotic.rlauxe.co.input.MvrFromActivity
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.CvrIF
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.estimate.makeFuzzedCardFromCard
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsvFile
import org.cryptobiotic.rlauxe.persist.json.readSamplePrns
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.OurPrng

private val logger = KotlinLogging.logger("SimMvrManager")

// TODO Can only be used for CLCA; possibly switch to using Vunder??
class SimMvrManager(auditRecord: AuditRecord, val input: StatewideInput): MvrManagerTestIF, PersistedMvrManager(auditRecord) {
    val sortedCards: List<AuditableCard> = emptyList()
    val sortedMvrs: List<AuditableCard> = emptyList() // the mvrs in the same order as the sorted cards
    private var mvrsForRound: List<AuditableCard> = emptyList()

    init {
        val prng = OurPrng(99L)

        // make these into cvr/mvr pairs. what about the sequence ??
        // we need to translate into canonical contest and candidate ids ...
        val mvrComparisons = MvrComparisons(input, input.mergedInfo().mergedContestInfo, keepLines = true)
        val mvrs = mutableListOf<AuditableCard>()
        mvrComparisons.mcounties.forEach { mcounty ->
            // data class MvrFromActivity(
            //    val dbId: Int,
            //    val county: String,
            //    val imprintedId: String,
            //    val discrepency: String, // what does this mean anyway ?? probably bogus
            //    val revision: String,
            //    val auditReason: AuditReason, // taken from contest, but duplicate when county targets multiple contests
            //    val timeOfSubmission: String,
            var index = 0
            mcounty.value.mvrs.forEach { mvr: MvrFromActivity ->
                // data class AuditableCard (
                //    val id: String, // enough info to find the card for a manual audit.
                //    val county: String, // enough info to find the card for a manual audit.
                //    val location: String, // enough info to find the card for a manual audit.
                //    val index: Int,  // index into the original, canonical list of cards, aka manifest index
                //    val prn: Long,   // psuedo random number
                //    val phantom: Boolean,
                //    val styleId: Int, // must have a styleId
                //    val contestIds: IntArray,   // these 3 form the cvr.votes map. will be empty if no cvr.
                //    val contestStarts: IntArray,
                //    val candidates: IntArray,
                //    val poolId: Int?,
                /*mvrs.add(
                    AuditableCard(
                        mvr.imprintedId, mvr.county, mvr.dbId.toString(), index, prng.next(), false,
                        styleId, contestIds, contestStarts, candidates,
                        null
                    )
                ) */
                index++
            }
        }
        // the order of the sortedCards cannot be changed once set.
        //sortedCards = mvrs.mapIndexed { idx, it -> AuditableCard.fromCvr(it, idx, prng.next()) }.sortedBy { it.prn }
        //sortedMvrs = sortedCards.map { AuditableCard.fromCvr(mvrs[it.index], it.index, it.prn) }
    }

    override fun sortedManifest(): SortedManifest {
        return SortedManifest.createFromAList(sortedCards)
    }

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>>  {
        val mvrs: List<MvrComparison> = MvrComparison.readFromFile(input.contestSelectionFile(round))
        val sampleNumbers = mvrsForRound.map { it.prn }

        val sampledCards = findSamples(sampleNumbers, auditableCards)
        require(sampledCards.size == mvrsForRound.size)
        val mvrCardPairs = mvrsForRound.zip(sampledCards)

        if (mvrWrite) {
            val countCards = writeCardCsvFile(Closer(sampledCards.iterator()), publisher.sampleCardsFile(round)) // sampleCards
            logger.info { "write ${countCards} cards to ${publisher.sampleCardsFile(round)}" }
        }
        return mvrCardPairs
    }

    // extract the cards with sampleNumbers from the cardManifest, optionally fuzz them, and write them to sampleMvrsFile
    // in our case, i think we can skip
    override fun setMvrsBySampleNumber(sampleNumbers: List<Long>, round: Int): List<AuditableCard> {
        return sortedMvrs
    }
}