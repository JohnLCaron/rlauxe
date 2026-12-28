package org.cryptobiotic.rlauxe.workflow

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.auditdir
import org.cryptobiotic.rlauxe.persist.clearDirectory
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsvFile
import org.cryptobiotic.rlauxe.persist.csv.writeCardPoolCsvFile
import org.cryptobiotic.rlauxe.persist.csv.writeCountyCardPoolCsvFile
import org.cryptobiotic.rlauxe.persist.csv.writeManifestCardCsvFile
import org.cryptobiotic.rlauxe.persist.json.writeContestsJsonFile
import org.cryptobiotic.rlauxe.persist.json.writeElectionInfoJsonFile
import org.cryptobiotic.rlauxe.persist.json.writeCardStylesJsonFile
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.datetime
import org.cryptobiotic.rlauxe.verify.VerifyElectionCommitment
import org.cryptobiotic.rlauxe.verify.VerifyResults
import org.cryptobiotic.rlauxe.verify.preAuditContestCheck
import java.nio.file.Path
import kotlin.io.path.Path

interface ElectionBuilder {
    fun electionInfo(): ElectionInfo
    fun contestsUA(): List<ContestWithAssertions>

    // only used in CreateElectionRecord to write to cardManifest.
    // if you immediately write to disk, you only need one pass through the cards iterator
    // this is the unsorted cardManifest, must have styleIds and poolIds; dont need styles added yet
    // does not include the votes unless the cvr exists.
    // null means it was already written
    fun cards() : CloseableIterator<AuditableCard>?
    fun mcards() : CloseableIterator<ManifestCard>? = null
    fun ncards(): Int

    fun cardStyles(): List<StyleIF>
    fun cardPools(): List<CardPoolIF>?
    fun countyAcPools(): List<CountyTabulation>? = null
    fun countyCvrPools(): List<CountyTabulation>? = null // for debugging

    // only used in CreateAuditRecord when sourceMvrs=testPrivateMvrs. supply one or these three:
    // transform mvrs to cardManifest; this iterator must remove the cvrs where needed, styles need not be merged
    fun unsortedMvrsInternal(): List<AuditableCard>? // for in-memory case
    fun unsortedMvrsExternal(): CloseableIterator<AuditableCard>? // for out-of-memory case
    // transform sortedCards to mvrs by adding simulated cvrs where neeeded
    fun cardToMvrTransformer(): ((AuditableCard) -> AuditableCard)? = null
}

private val logger = KotlinLogging.logger("CreateElectionRecord")

fun createElectionRecord(election: ElectionBuilder, topdir: String, control: ContestSampleControl? = null, clear: Boolean = false, verify: Boolean = false) {
    if (clear) clearDirectory(Path(topdir))

    val errs = validateOutputDir(Path.of(topdir))
    if (errs.hasErrors()) {
        logger.error { errs.toString() }
        throw RuntimeException(errs.toString())
    }
    val errs2 = validateOutputDir(Path.of("$topdir/$auditdir"))
    if (errs2.hasErrors()) {
        logger.error { errs2.toString() }
        throw RuntimeException(errs2.toString())
    }

    val publisher = Publisher(topdir)
    val electionInfo = election.electionInfo()
    val version = ElectionBuilder::class.java.getPackage().getImplementationVersion() ?: org.cryptobiotic.rlauxe.util.currentVersion
    electionInfo.addMetadata("version", version)
    electionInfo.addMetadata("date created", datetime())
    writeElectionInfoJsonFile(electionInfo, publisher.electionInfoFile())
    logger.info{"createElectionRecord writeElectionInfoJsonFile to ${publisher.electionInfoFile()}\n  $electionInfo"}

    val cardStyles = election.cardStyles()
    if (cardStyles.isNotEmpty()) {
        writeCardStylesJsonFile(cardStyles, publisher.cardStylesFile())
        logger.info { "createElectionRecord write ${cardStyles.size} cardStyles to ${publisher.cardStylesFile()}" }
    } else {
        logger.error { "cardStyles cant be empty"}
    }

    val cardPools = election.cardPools()
    if (!cardPools.isNullOrEmpty()) {
        writeCardPoolCsvFile(cardPools, publisher.cardPoolsFile())
        logger.info { "createElectionRecord write ${cardPools.size} cardPools to ${publisher.cardPoolsFile()}" }
    }

    val countyCardPools = election.countyAcPools()
    if (!countyCardPools.isNullOrEmpty()) {
        writeCountyCardPoolCsvFile(countyCardPools, publisher.countyCardPoolsFile())
        logger.info { "createElectionRecord write ${countyCardPools.size} countyCardPoolsFile to ${publisher.countyCardPoolsFile()}" }
    }

    val countyCvrPools = election.countyCvrPools()
    if (!countyCvrPools.isNullOrEmpty()) {
        writeCountyCardPoolCsvFile(countyCvrPools, publisher.countyCvrPoolsFile())
        logger.info { "createElectionRecord write ${countyCvrPools.size} countyCvrPools to ${publisher.countyCvrPoolsFile()}" }
    }

    /* val cards = election.cards()
    if (cards != null) { // null means it was already written
        val countCvrs = writeCardCsvFile(cards, publisher.cardManifestFile())
        // createZipFile(publisher.cardManifestFile(), delete = true)
        logger.info { "createElectionRecord write ${countCvrs} cards to ${publisher.cardManifestFile()}" }
    } */

    val mcards = election.mcards()
    if (mcards != null) {
        val countCvrs = writeManifestCardCsvFile(mcards, publisher.manifestCardFile())
        logger.info { "createElectionRecord write ${countCvrs} mcards to ${publisher.manifestCardFile()}" }
    }

    // by calling preAuditContestCheck here, we change the contest.preAuditStatus before the contests are written
    // but we dont have the ContestSampleControl yet.
    // TODO move minMargin checks to electionInfo? Or skip that here, but allow to change later ??
    val contestsUA = election.contestsUA()

    val results = VerifyResults()
    results.addMessage("---VerifyElection on $topdir")
    preAuditContestCheck(contestsUA, control, results)

    // write contests
    writeContestsJsonFile(contestsUA, publisher.contestsFile())
    logger.info{"createElectionRecord write ${contestsUA.size} contests to ${publisher.contestsFile()}"}

    // taking forever - make optional
    if (verify) {
        val verifyECResults = VerifyElectionCommitment(topdir).verify()
        if (verifyECResults.hasErrors) {
            logger.error { "createElectionRecord VerifyElectionCommitment failed: ${verifyECResults}" }
        }
    }
}
