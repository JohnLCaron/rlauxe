package org.cryptobiotic.rlauxe.workflow

import com.github.michaelbull.result.unwrap
import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.AuditRoundIF
import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.readCardPoolCsvFile
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.json.readCardStylesJsonFile
import org.cryptobiotic.rlauxe.persist.protobuf.ProtoCardIterator
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.OurPrng
import org.cryptobiotic.rlauxe.util.Prng
import org.cryptobiotic.rlauxe.util.Stopwatch
import java.nio.file.Files
import kotlin.io.path.Path

private val logger = KotlinLogging.logger("MvrManagerForTesting")

// simulated cvrs, mvrs for testing are sorted and kept here in memory
// not persistent; no AuditRecord
// TODO can we redo this as a MvrSource?
class MvrManagerForTesting(
    cvrs: List<AuditableCard>,
    mvrs: List<AuditableCard>,
    prng: Prng,
    val pools: List<CardPool>? = null,
) : MvrManager, MvrManagerTestIF {

    val sortedCards: List<AuditableCard>
    val sortedMvrs: List<AuditableCard> // the mvrs in the same order as the sorted cards
    private var mvrsForRound: List<AuditableCard> = emptyList()

    /* init {
        // the order of the sortedCards cannot be changed once set.
        sortedCards = cvrs.mapIndexed { idx, it -> AuditableCard.fromCvr(it, idx, prng.next()) }.sortedBy { it.prn }
        sortedMvrs = sortedCards.map { AuditableCard.fromCvr(mvrs[it.index], it.index, it.prn) }
    } */

    init {
        // the order of the sortedCards cannot be changed once set.
        sortedCards = cvrs.mapIndexed { idx, cvr -> cvr.copy(index=idx, prn=prng.next()) }.sortedBy { it.prn }
        sortedMvrs = sortedCards.map { mvrs[it.index].copy( index=it.index, prn=it.prn) }
    }

    override fun sortedManifest(): SortedManifest {
        return SortedManifest.createFromAList(sortedCards)
    }

    override fun pools() = pools
    override fun styles() = pools

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<AuditableCard, AuditableCard>> {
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

class MvrManagerForTestingA(
    cvrs: List<AuditableCard>,
    mvrs: List<AuditableCard>,
    seed: Long,
    val pools: List<CardPool>? = null,
) : MvrManager, MvrManagerTestIF {

    val sortedCards: List<AuditableCard>
    val sortedMvrs: List<AuditableCard> // the mvrs in the same order as the sorted cards
    private var mvrsForRound: List<AuditableCard> = emptyList()

    init {
        // the order of the sortedCards cannot be changed once set.
        val prng = OurPrng(seed)
        sortedCards = cvrs.mapIndexed { idx, it -> it.copy( index=idx, prn = prng.next()) }.sortedBy { it.prn }
        sortedMvrs = sortedCards.map { mvrs[it.index].copy(index = it.index, prn = it.prn) }
    }

    override fun sortedManifest(): SortedManifest {
        return SortedManifest.createFromAList(sortedCards)
    }

    override fun pools() = pools
    override fun styles() = pools

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<AuditableCard, AuditableCard>> {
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

// runs audit rounds until finished. return last audit round
// otherwise run one round at a time with PersistentAudit
fun runTestAuditToCompletion(name: String, workflow: AuditWorkflow, quiet: Boolean=true, maxRounds:Int=10): AuditRoundIF? {
    val stopwatch = Stopwatch()

    var nextRound: AuditRoundIF? = null
    var complete = false
    while (!complete) {
        nextRound = workflow.startNewRound(quiet=quiet)
        val roundidx = nextRound.roundIdx
        if (nextRound.samplePrns.isEmpty()) {
            complete = true

        } else {
            stopwatch.start()

            // workflow MvrManager must implement MvrManagerTest, else Exception
            (workflow.mvrManager() as MvrManagerTestIF).setMvrsBySampleNumber(nextRound.samplePrns, nextRound.roundIdx)

            logger.debug {"runTestAuditToCompletion $name round=${roundidx}"}
            complete = workflow.runAuditRound(nextRound, quiet=quiet)
            nextRound.auditWasDone = true
            nextRound.auditIsComplete = complete
            // println(" runAudit $name ${nextRound.roundIdx} done=$complete samples=${nextRound.samplePrns.size}")
            if (nextRound.roundIdx > maxRounds) {
                logger.warn {" runAudit $name ${roundidx} exceeded maxRounds = $maxRounds"}
                // TODO set contest status ??
                nextRound = null
                break
            }  // safety net
        }
    }

    return nextRound // workflow.auditRounds().last() // hmm how do we indicate the riskLimit wasnt satisfied?
}

/////////////////////////////////////////////////////////////////
// no AuditRecord, pass in publisher...

fun readSortedManifest(publisher: Publisher, infos: Map<Int, ContestInfo>, ncards: Int): SortedManifest {
    val styles = readStyles(publisher) ?: readCardPools(publisher, infos) ?: emptyList() // which is preferrred ?

    // first look for sortedCardsProtoFile, use if present, else use sortedCardsFile
    if (Files.exists(Path(publisher.sortedCardsProtoFile()))) {
        val sortedCardsIter = CloseableIterable { ProtoCardIterator(publisher.sortedCardsProtoFile(), styles = styles) }
        return SortedManifest(sortedCardsIter, ncards)
    }

    val mergedCards = CloseableIterable { readCardsCsvIterator(publisher.sortedCardsFile(), AddStyles(styles)) }
    return SortedManifest(mergedCards, ncards)
}

fun readStyles(publisher: Publisher): List<CardStyle>? {
    return if (!Files.exists(Path(publisher.cardStylesFile()))) null else {
        val batchesResult = readCardStylesJsonFile(publisher.cardStylesFile())
        if (batchesResult.isOk) batchesResult.unwrap() else {
            logger.error{ "$batchesResult" }
            null
        }
    }
}

fun readCardPools(publisher: Publisher, infos: Map<Int, ContestInfo>): List<CardPool>? {
    return if (!Files.exists(Path(publisher.cardPoolsFile()))) null
    else readCardPoolCsvFile(publisher.cardPoolsFile(), infos)
}
