package org.cryptobiotic.rlauxe.workflow

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.bin.writeFastSamplingCards
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.csv.readManifestCards
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsvFile
import org.cryptobiotic.rlauxe.persist.json.writeAuditCreationConfigJsonFile
import org.cryptobiotic.rlauxe.persist.json.writeAuditRoundConfigJsonFile
import org.cryptobiotic.rlauxe.persist.protobuf.ProtoCardIterator
import org.cryptobiotic.rlauxe.persist.protobuf.writeProtoCards
import org.cryptobiotic.rlauxe.persist.validateOutputDirOfFile
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.Prng
import org.cryptobiotic.rlauxe.util.SortMerge
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.verify.VerifyAuditCommitment
import kotlin.use

private val logger = KotlinLogging.logger("CreateAuditRecord")

// fastSampling requires every card has a style; all styles must be in styleMap when reading (no fromCvr or phantoms)
fun createAuditRecord(config: Config,
                      election: ElectionBuilder,
                      topdir: String,
                      externalSortDir: String? = null,
                      verify: Boolean = false,
                      sortManifest: Boolean = true,
                      fastSampling: Boolean = true) {

    val publisher = Publisher(topdir)
    writeAuditCreationConfigJsonFile(config.creation, publisher.auditCreationConfigFile())
    logger.info{"writeAuditCreationConfig to ${publisher.auditCreationConfigFile()}\n  ${config.creation}"}

    val errs = writeAuditRoundConfigJsonFile(config.round, publisher.auditRoundProtoFile())
    if (errs.hasErrors()) throw RuntimeException(errs.toString())
    logger.info{"writeAuditRound to ${publisher.auditRoundProtoFile()}\n  ${config.round}"}

    if (sortManifest) { // sortManifest false for uniform sampling
        if (externalSortDir == null) { // TODO make explicit
            sortManifestInternal(publisher, config)
        } else {
            sortManifestExternal(externalSortDir, publisher, config)
        }
        if (fastSampling) {
            makeFastCards(publisher, election.cardStyles())
        }

        // save Mvrs for testing and diagnostics
        // cant write the sorted mvrs until after sortedCards is written
        // TODO perhaps we should always just modify on the fly, instead of storing ?? makes things simpler
        if (config.election.mvrSource == MvrSource.testPrivateMvrs) {
            val transform = election.cardToMvrTransformer()
            if (transform != null) {
                transformSortedCvrsToMvrs(publisher, transform)
            } else {
                val unsortedMvrs = election.unsortedMvrsInternal()
                if (unsortedMvrs != null) {
                    writePrivateMvrsInternal(publisher, unsortedMvrs, config.createPrng())
                } else {
                    val unsortedCards = election.unsortedMvrsExternal()
                    if (unsortedCards != null && externalSortDir != null) {
                        // TODO we are doing two external sorts, one for cvrs and one for mvrs. seems wasteful
                        externalSortAndWrite(
                            externalSortDir,
                            publisher.sortedMvrsFile(),
                            unsortedCards,
                            prng = config.createPrng()
                        )
                        logger.info { "createAuditRecord wrotePrivateMvrs to ${publisher.sortedMvrsFile()}" }
                    } else {
                        logger.warn { "createAuditRecord did not create private mvrs; not available for ${election.javaClass} auditType ${config.auditType}" }
                    }
                }
            }
        }
    }

    if (verify) {
        val verifyACResults = VerifyAuditCommitment(topdir).verify()
        if (verifyACResults.hasErrors) {
            logger.error { "createAuditRecord VerifyAuditCommitment failed: ${verifyACResults}" }
        }
    }
}

// assumes that the CardManifest has already been written
fun sortManifestInternal(publisher: Publisher, config: Config,) {
    val unsortedManifestCards = readManifestCards(publisher.manifestCardFile()) { it }
    val sortedCards = createSortedManifestCardsInternal(unsortedManifestCards, config.createPrng())
    val countCards = writeCardCsvFile(Closer(sortedCards.iterator()), publisher.sortedCardsFile())
    // createZipFile(publisher.sortedCardsFile(), delete = true)
    logger.info{"sortManifestInternal ${countCards} cards to ${publisher.sortedCardsFile()}"}
}

fun createSortedCardsInternal(unsortedCards: CloseableIterator<AuditableCard>, prng: Prng,) : List<AuditableCard> {
    val cards = mutableListOf<AuditableCard>()
    unsortedCards.use { cardIter ->
        while (cardIter.hasNext()) {
            val unsorted = cardIter.next()
            val nextPrn = prng.next()
            cards.add( unsorted.copy(prn = nextPrn))
        }
    }
    return cards.sortedBy { it.prn }
}

fun createSortedManifestCardsInternal(unsortedCards: CloseableIterator<ManifestCard>, prng: Prng,) : List<AuditableCard> {
    val cards = mutableListOf<AuditableCard>()
    var index = 1
    unsortedCards.use { cardIter ->
        while (cardIter.hasNext()) {
            val unsorted = cardIter.next()
            val nextPrn = prng.next()
            cards.add( unsorted.toAuditableCard(index = index, prn = nextPrn))
            index++
        }
    }
    return cards.sortedBy { it.prn }
}

// assumes that the CardManifest has already been written
fun sortManifestExternal(topdir: String, publisher: Publisher, config: Config) {
    /* val unsortedCards = readCardsCsvIterator(publisher.cardManifestFile()) { it } // no transform needed
    externalSortAndWrite(topdir, publisher.sortedCardsFile(), unsortedCards, config.createPrng()) */

    val unsortedManifestCards = readManifestCards(publisher.manifestCardFile()) { it }
    externalSortAndWriteManifestCards(topdir, publisher.sortedCardsFile(), unsortedManifestCards, config.createPrng())
}

fun makeFastCards(publisher: Publisher, styles: List<StyleIF>): Int {
    val stopwatch = Stopwatch()

    // copy sortedCards csv to sortedCards proto file for better performance
    val sortedCards = readCardsCsvIterator(publisher.sortedCardsFile(), AddStyles(styles))
    writeProtoCards(sortedCards, publisher.sortedCardsProtoFile())

    // extract info from sorted proto cards for a super compact "samplingCards" binary file
    val bufferSize = 100_000
    val protoIter = ProtoCardIterator(publisher.sortedCardsProtoFile(), bufferSize, styles)
    val ncards = writeFastSamplingCards(protoIter, styles, publisher.fastSamplingFile())

    logger.info{"makeFastCards ${ncards} took ${stopwatch}"}
    return ncards
}

fun transformSortedCvrsToMvrs(publisher: Publisher, transform: ((AuditableCard) -> AuditableCard)) {
    logger.debug{"transformSortedCvrsToMvrs to ${publisher.sortedCardsFile()}" }
    val transformedIter = readCardsCsvIterator(publisher.sortedCardsFile(), transform = transform)
    val errs = writeCardCsvFile(Closer(transformedIter.iterator()), publisher.sortedMvrsFile())
    if (errs.hasErrors()) throw RuntimeException(errs.toString())
    logger.info{"transformSortedCvrsToMvrs to ${publisher.sortedMvrsFile()}"}
}

fun externalSortAndWrite(topdir: String, outputFile: String, unsortedCards: CloseableIterator<AuditableCard>, prng: Prng) {
    val sorter = SortMerge<AuditableCard>("$topdir/sortChunks", outputFile = outputFile, prng = prng)
    sorter.run(
        cardIter = unsortedCards,
        toCard = { from: AuditableCard, index: Int, prn: Long -> from.copy(index = index, prn = prn) }
    )
}

fun externalSortAndWriteManifestCards(topdir: String, outputFile: String, unsortedCards: CloseableIterator<ManifestCard>, prng: Prng) {
    val sorter = SortMerge<ManifestCard>("$topdir/sortMChunks", outputFile = outputFile, prng = prng)
    sorter.run(
        cardIter = unsortedCards,
        toCard = { from: ManifestCard, index: Int, prn: Long -> from.toAuditableCard(index = index, prn = prn) }
    )
}

// internal sort of unsortedMvrs (must be in canonical order) to sorted by prn
fun writePrivateMvrsInternal(publisher: Publisher, unsortedMvrs: List<AuditableCard>, prng: Prng) {
    validateOutputDirOfFile(publisher.sortedMvrsFile())

    // val mvrCardIter = MvrsToCardsWithBatchNameIterator( mvrIter, batches ?: emptyList(), phantomCvrs = null, seed = seed)

    // add the prn
    val mvrIter = unsortedMvrs.iterator()
    val mvrCards = mutableListOf<AuditableCard>()
    while (mvrIter.hasNext()) {
        mvrCards.add( mvrIter.next().copy(prn=prng.next()) )
    }

    val sortedMvrs = mvrCards.sortedBy { it.prn }
    val countMvrs = writeCardCsvFile(Closer(sortedMvrs.iterator()), publisher.sortedMvrsFile())
    logger.info{"writeSortedMvrs ${countMvrs} mvrs to ${publisher.sortedMvrsFile()}"}
}