package org.cryptobiotic.rlauxe.workflow

import com.github.michaelbull.result.unwrap
import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.core.CvrIF
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.readCardsAndMergeToList
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsvFile
import org.cryptobiotic.rlauxe.persist.json.readSamplePrnsJsonFile
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.ErrorMessages
import org.cryptobiotic.rlauxe.verify.verifyMvrCardPairs

// assumes that the mvrs have been set externally into the election record, eg by EnterMvrsCli.
// mvrWrite: skip writing when doing runRoundAgain
open class PersistedAuditManager(val auditRecord: AuditRecord, val mvrWrite: Boolean = true): AuditManager, MvrManager {
    val config = auditRecord.config
    val contestsUA = auditRecord.contests.filter { it.preAuditStatus == TestH0Status.InProgress } // note: only InProgress
    val publisher = Publisher(auditRecord.topdir)

    val styles by lazy { auditRecord.readCardStyles2() + (auditRecord.readCardPools() ?: emptyList()) }
    // val sortedManifest by lazy { auditRecord.readSortedManifest(styles) }
    // val auditableCards: CloseableIterator<AuditableCard> by lazy {  sortedManifest.cardIterable.iterator() }

    //// problem is that you lose the cache when you close and open the AuditRecord between samplings
    val cachedCards : List<SamplingCardIF>? by lazy {
        val scards = auditRecord.readFastSamplingCards(styles)
        if (scards == null) null else {
            val cards = mutableListOf<SamplingCardIF>()
            val siter = scards.iterator()
            while (siter.hasNext()) {
                cards.add(siter.next())
            }
            cards.toList()
        }
    }

    override fun cardManifest(): CloseableIterable<AuditableCard> {
        return CloseableIterable { readCardsCsvIterator(publisher.sortedCardsFile(), AddStyles(styles)) }
    }
    override fun samplingCards(): CloseableIterable<SamplingCardIF> {
        return if (cachedCards != null) CloseableIterable { cachedCards!!.iterator() } else cardManifest()
    }

    override fun topdir() = auditRecord.topdir

    // override fun sortedManifest() = sortedManifest
    override fun styles() = styles

    override fun pools() = auditRecord.readCardPools()
    override fun countyTabulations() = auditRecord.readCountyCardPools(styles)
    override fun countyCvrTabulations() = auditRecord.readCountyCvrPools(styles)

    // each county gets a VunderPool that holds the county contest vote totals
    // these can only be used once and cant be shared
    override fun makeVunders() : Map<String, VunderBatches>  {
        val countyTabs = auditRecord.readCountyCardPools(styles)
        return if (countyTabs == null) emptyMap() else {
            countyTabs.map { countyPool ->
                val vunders = countyPool.contestTabs.mapValues {
                    it.value.votesAndUndervotes(null, it.value.ncards(), true)
                }
                val onePool = VunderPool(vunders, Pair(countyPool.countyName, countyPool.countyPoolsId), true)
                VunderBatches(countyPool.countyName, countyPool.styles, onePool)
            }.associateBy { it.name }
        }
    }

    //// mvrManager
    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>>  {
        val mvrsForRound = readMvrsForRound(round)
        val sampleNumbers = mvrsForRound.map { it.prn }

        val sampledCards = findSamples(sampleNumbers, cardManifest().iterator())
        require(sampledCards.size == mvrsForRound.size)
        val mvrCardPairs = mvrsForRound.zip(sampledCards)

        if (checkValidity) {
            val errs = ErrorMessages("PersistedMvrManager")
            verifyMvrCardPairs(mvrCardPairs, errs)
            if (errs.hasErrors()) {
                logger.error{ " ${auditRecord.showName()} verifyMvrCardPairs $errs" }
            }
        }

        if (mvrWrite) {
            val errs = writeCardCsvFile(Closer(sampledCards.iterator()), publisher.sampleCardsFile(round)) // sampleCards
            logger.info { "write ${sampledCards.size} cards to ${publisher.sampleCardsFile(round)}" }
        }

        return mvrCardPairs
    }

    // TODO hide this: dont use this directly, use workflow.mvrManager().writeMvrsForRound(roundIdx)
    // uses private/sortedMvrsFile.cvs
    override fun writeMvrsForRound(round: Int): Int {
        val resultSamples = readSamplePrnsJsonFile(publisher.samplePrnsFile(round))
        if (resultSamples.isErr) logger.error{"$resultSamples"}
        require(resultSamples.isOk)
        val sampleNumbers = resultSamples.unwrap()

        val mergedMvrIter = readCardsCsvIterator(publisher.sortedMvrsFile(), AddStyles(styles))
        val sampledMvrs = findSamples(sampleNumbers, mergedMvrIter)
        require(sampledMvrs.size == sampleNumbers.size)

        // validate
        sampledMvrs.forEachIndexed { index, mvr ->
            require(mvr.prn() == sampleNumbers[index])
        }

        val errs = writeCardCsvFile(Closer(sampledMvrs.iterator()), publisher.sampleMvrsFile(round))
        if (errs.hasErrors()) throw RuntimeException(errs.toString())
        return sampledMvrs.size
    }

    // the sampleMvrsFile is added externally for real audits, and by MvrManagerTestFromRecord for test audits
    // it must be in the same order as the sorted cards
    // it is placed into publisher.sampleMvrsFile(round), and this method just reads from that file.
    // return complete list of mvrs used for this round
    private fun readMvrsForRound(round: Int): List<AuditableCard> {
        return readCardsAndMergeList(publisher.sampleMvrsFile(round))
    }

    // TODO findSamples wantst he mvrs in sorted order
    fun enterMvrsForRound(round: Int, mvrs: CloseableIterable<AuditableCard>, errs: ErrorMessages): Boolean {
        val sampledPrnsResult = readSamplePrnsJsonFile(publisher.samplePrnsFile(round))
        if (sampledPrnsResult.isErr) {
            logger.error{ "$sampledPrnsResult" } // needed?
            errs.addNested(sampledPrnsResult.component2()!!)
            return false
        }

        require(sampledPrnsResult.isOk)
        val sampledPrns = sampledPrnsResult.unwrap()

        val sampledMvrs = findSamples(sampledPrns, mvrs.iterator()) // what does this do
        require(sampledMvrs.size == sampledPrns.size)

        // validate
        sampledMvrs.forEachIndexed { index, mvr ->
            require(mvr.prn() == sampledPrns[index])
        }

        // TODO NEXTASK is this all prns or just new? humans want just new
        val errs = writeCardCsvFile(sampledMvrs , publisher.sampleMvrsFile(round))
        if (errs.hasErrors()) throw RuntimeException(errs.toString())
        logger.info{"enterMvrs write sampledMvrs to '${publisher.sampleMvrsFile(round)}' for round $round"}

        return true
    }

    fun readCardsAndMerge(filename: String): CloseableIterator<AuditableCard> {
        return readCardsCsvIterator(filename, AddStyles(styles))
    }

    fun readCardsAndMergeList(filename: String): List<AuditableCard> {
        return readCardsAndMergeToList(filename, styles)
    }

    companion object {
        private val logger = KotlinLogging.logger("PersistedMvrManager")
        private val checkValidity = true
    }
}



