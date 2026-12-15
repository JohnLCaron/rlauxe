package org.cryptobiotic.rlauxe.persist

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import com.github.michaelbull.result.unwrapError
import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.AuditCreationConfig
import org.cryptobiotic.rlauxe.audit.AuditRound
import org.cryptobiotic.rlauxe.audit.AuditRoundConfig
import org.cryptobiotic.rlauxe.audit.AuditRoundIF
import org.cryptobiotic.rlauxe.audit.AuditRoundResult
import org.cryptobiotic.rlauxe.audit.StyleIF
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.audit.ClcaConfig
import org.cryptobiotic.rlauxe.audit.Config
import org.cryptobiotic.rlauxe.audit.ContestRound
import org.cryptobiotic.rlauxe.audit.ContestSampleControl
import org.cryptobiotic.rlauxe.audit.CountyPools
import org.cryptobiotic.rlauxe.audit.SamplingCardIF
import org.cryptobiotic.rlauxe.audit.SimulationControl
import org.cryptobiotic.rlauxe.persist.bin.FastSamplingCardIterator
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.readCardPoolCsvFile
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.csv.readCountyPoolsCsvFile
import org.cryptobiotic.rlauxe.persist.json.*
import org.cryptobiotic.rlauxe.persist.protobuf.ProtoCardIterator
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.ErrorMessages
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.collections.minOfOrNull
import kotlin.io.path.Path

interface AuditRecordIF {
    val topdir: String
    val config: Config
    val contests: List<ContestWithAssertions>
    val rounds: List<AuditRoundIF>

    fun readSortedManifest(styles: List<StyleIF>): SortedManifest
    fun readFastSamplingCards(styles: List<StyleIF>): CloseableIterable<SamplingCardIF>?

    fun readOneShotMvrs(): Map<Int, Int>
    fun readCardStyles(): List<StyleIF>
    fun name(): String
}

open class AuditRecord(
    override val topdir: String,
    override val config: Config,
    override val contests: List<ContestWithAssertions>,
    override val rounds: List<AuditRound>,
    val nmvrs: Int // number of mvrs already sampled
): AuditRecordIF {
    val publisher = Publisher(topdir)
    val electionInfo = config.election
    var isPartial = false

    fun setPartial(): AuditRecord {
        isPartial = true
        return this
    }

    override fun name() = electionInfo.electionName // it.location.substring(stateRecord.location.length)

    override fun readFastSamplingCards(styles: List<StyleIF>): CloseableIterable<SamplingCardIF>? {
        if (!Files.exists(Path(publisher.fastSamplingFile()))) return null
        return CloseableIterable {
            // logger.info{"readSamplingCards at ${publisher.fastSamplingFile()}"}
            FastSamplingCardIterator(publisher.fastSamplingFile(), styles, bufferSize = 100_000)
        }
    }

    // TODO should styles be optional ?
    override fun readSortedManifest(styles: List<StyleIF>): SortedManifest {
        // first look for sortedCardsProtoFile, use if present, else use sortedCardsFile
        if ( Files.exists(Path(publisher.sortedCardsProtoFile()))) {
            val sortedCardsIter = CloseableIterable { ProtoCardIterator(publisher.sortedCardsProtoFile(), styles = styles) }
            return SortedManifest(sortedCardsIter, electionInfo.totalCardCount)
        }

        val mergedCards = CloseableIterable { readCardsCsvIterator(publisher.sortedCardsFile(), AddStyles(styles)) }
        return SortedManifest(mergedCards, electionInfo.totalCardCount)
    }

    // I think cant be null
    override fun readCardStyles(): List<StyleIF> {
        if (Files.exists(Path(publisher.cardStylesFile()))) {
            val stylesResult = readCardStylesJsonFile(publisher.cardStylesFile())
            if (stylesResult.isOk) return stylesResult.unwrap() else {
                logger.error{ "$stylesResult" }
                throw RuntimeException(stylesResult.toString())
            }
        }
        throw RuntimeException("${publisher.cardStylesFile()} does not exist")
    }

    fun readCardPools(): List<CardPool>? {
        val infos = contests.map { it.contest.info() }.associateBy { it.id }
        return if (!Files.exists(Path(publisher.cardPoolsFile()))) null
               else readCardPoolCsvFile(publisher.cardPoolsFile(), infos)
    }

    fun readCountyCardPools(styles: List<StyleIF>): List<CountyPools>? {
        return if (!Files.exists(Path(publisher.countyCardPoolsFile()))) null
        else readCountyPoolsCsvFile(publisher.countyCardPoolsFile(), styles)
    }

    fun readCountyCvrPools(styles: List<StyleIF>): List<CountyPools>? {
        return if (!Files.exists(Path(publisher.countyCvrPoolsFile()))) null
        else readCountyPoolsCsvFile(publisher.countyCvrPoolsFile(), styles)
    }

    // return contestId -> nmvrs
    override fun readOneShotMvrs(): Map<Int, Int> {
        if (!Files.exists(Path(publisher.privateOneshotFile()))) {
            return emptyMap()
        }
        val file = File(publisher.privateOneshotFile())

        val result = mutableMapOf<Int, Int>()
        file.useLines { lines ->
            lines.forEach { line ->
                val tokens = line.split(":")
                val id = tokens[0].trim().toInt()
                val nmvrs = tokens[1].trim().toInt()
                result[id] = nmvrs

            }
        }
        return result
    }

    // for each contest, the last round that was used (optional filter on success) and total mvrs used
    fun contestRounds(successOnly: Boolean = false): Pair<Map<Int, ContestRound>, Int> {
        val contestsMap = mutableMapOf<Int, ContestRound>() // Map<id, round>, nmvrs
        var nmvrs = 0
        rounds.forEach { auditRound ->
            auditRound.contestRounds.forEach { contestRound ->
                if (!successOnly || contestRound.status.success)
                    contestsMap[contestRound.id] = contestRound
            }
            nmvrs += auditRound.newmvrs
        }
        return Pair(contestsMap, nmvrs)
    }

    // look through all the ContestRounds for this contest: for min assertion AuditResult, find the smallest pmin.
    fun contestMeasuredRisk(contestUA: ContestWithAssertions): Double? {
        val assertionId = contestUA.minAssertion()?.assorter?.hashcodeDesc() ?: return null
        val auditResults = mutableListOf<AuditRoundResult>() // Map<id, round>, nmvrs
        rounds.forEach { auditRound ->
            auditRound.contestRounds.filter{ it.id == contestUA.id }.forEach { contestRound ->
                contestRound.assertionRounds.filter{ it.assertion.assorter.hashcodeDesc() == assertionId }.forEach { assertionRound ->
                    if (assertionRound.auditResult != null) auditResults.add(assertionRound.auditResult!!)
                }
            }
        }
        return if (auditResults.isEmpty()) null else {
            auditResults.minOfOrNull { it.pmin }
        }
    }

    fun showName(): String {
        return "audit $topdir election ${electionInfo.electionName}"
    }

    override fun toString() = buildString {
        append("AuditRecord ${name()} location='$topdir'\n$config")
        appendLine("contests")
        contests.forEach{ appendLine("  $it")}
        appendLine("rounds")
        rounds.forEach{ appendLine(it)}
    }

    companion object {
        private val logger = KotlinLogging.logger("AuditRecord")

        // checks all types of AuditRecordIF
        fun checkExists(topdir: String?): Boolean {
            if (topdir == null) return false
            if (CountyAuditRecord.checkExists(topdir)) return true
            if (CompositeAuditRecord.checkExists(topdir)) return true
            if (checkAuditRecordExists(topdir)) return true
            return false
        }

        // check for just an AuditRecord
        fun checkAuditRecordExists(topdir: String?): Boolean {
            if (topdir == null) return false
            val publisher = Publisher(topdir)
            if (!exists(publisher.electionInfoFile())) return false
            if (!exists(publisher.sortedCardsProtoFile()) && !exists(publisher.cardManifestFile())) return false
            if (!exists(publisher.contestsFile())) return false
            return true
        }

        // reads all types of AuditRecordIF
        fun read(topdir: String): AuditRecordIF? {

            if (CountyAuditRecord.checkExists(topdir)) {
                val countyAudit = CountyAuditRecord.readFrom(topdir)
                if (countyAudit != null) return countyAudit
            }

            /* if (CountyComposite.checkExists(topdir)) {
                val countyComposite = CountyComposite.readFrom(topdir)
                if (countyComposite != null) return countyComposite
            } */

            if (CompositeAuditRecord.checkExists(topdir)) {
                val compositeRecord = CompositeAuditRecord.readFrom(topdir)
                if (compositeRecord != null) return compositeRecord
            }

            val auditRecordResult = readWithResult(topdir)
            if (auditRecordResult.isOk) {
                return auditRecordResult.unwrap()
            } else {
                logger.error { auditRecordResult.toString() }
                return null
            }
        }

        // reads an AuditRecord
        fun readWithResult(topdir: String): Result<AuditRecord, ErrorMessages> {
            val errs = ErrorMessages("readAuditRecord from '${topdir}'")

            val publisher = Publisher(topdir)
            val electionInfoResult = readElectionInfoJsonFile(publisher.electionInfoFile())
            val electionInfo = if (electionInfoResult.isOk) electionInfoResult.unwrap() else {
                errs.addNested(electionInfoResult.unwrapError())
                null
            }

            val auditCreationConfigResult = readAuditCreationConfigJsonFile(publisher.auditCreationConfigFile())
            val auditCreationConfig = if (auditCreationConfigResult.isOk) auditCreationConfigResult.unwrap() else {
                errs.addNested(auditCreationConfigResult.unwrapError())
                null
            }

            val auditRoundConfigResult = readAuditRoundConfigJsonFile(publisher.auditRoundProtoFile())
            val auditRoundProtoConfig = if (auditRoundConfigResult.isOk) auditRoundConfigResult.unwrap() else {
                errs.addNested(auditRoundConfigResult.unwrapError())
                null
            }

            val contestsResults = readContestsJsonFile(publisher.contestsFile())
            val contests = if (contestsResults.isOk) contestsResults.unwrap()  else {
                errs.addNested(contestsResults.unwrapError())
                null
            }
            if (errs.hasErrors()) return Err(errs)

            var countMvrsUsed = 0

            var lastRoundConfig: AuditRoundConfig? = null
            var prevAuditRound : AuditRound? = null
            val rounds = mutableListOf<AuditRound>()
            for (roundIdx in 1..publisher.currentRound()) {
                val samplePrnsResult = readSamplePrnsJsonFile(publisher.samplePrnsFile(roundIdx))
                val samplePrns = if (samplePrnsResult.isOk) samplePrnsResult.unwrap() else {
                    errs.addNested(samplePrnsResult.unwrapError())
                    null
                }
                if (errs.hasErrors()) return Err(errs)

                // AuditStateFile doesnt exist until audit is run
                val auditStateFile = publisher.auditFile(roundIdx)
                if (Files.exists(Path.of(auditStateFile))) {
                    val auditRound = readAuditRoundJsonFile(
                        auditStateFile,
                        contests!!,
                        samplePrns!!,
                        prevAuditRound,
                    )
                    if (auditRound.isOk) {
                        prevAuditRound = auditRound.unwrap() as AuditRound
                        rounds.add(prevAuditRound)
                        countMvrsUsed += prevAuditRound.newmvrs
                    } else {
                        errs.addNested(auditRound.unwrapError())
                    }
                } else {
                    val auditEstFile = publisher.auditEstFile(roundIdx)
                    if (Files.exists(Path.of(auditEstFile))) {
                        val auditEstRound = readAuditRoundJsonFile(
                            auditEstFile,
                            contests!!,
                            samplePrns!!,
                            prevAuditRound,
                        )
                        if (auditEstRound.isOk) {
                            prevAuditRound = auditEstRound.unwrap() as AuditRound
                            rounds.add(auditEstRound.unwrap() as AuditRound)
                            countMvrsUsed += prevAuditRound.newmvrs  // nonzero ?

                        } else {
                            errs.addNested(auditEstRound.unwrapError())
                        }
                    }
                }

                // new way of storing config
                // readAuditRoundConfigJsonFile(filename: String): Result<AuditRoundConfig, ErrorMessages>
                val auditRoundConfigResult = readAuditRoundConfigJsonFile(publisher.auditRoundConfigFile(roundIdx))
                val auditRoundConfig = if (auditRoundConfigResult.isOk) auditRoundConfigResult.unwrap() else {
                    errs.addNested(auditRoundConfigResult.unwrapError())
                    null
                }
                if (auditRoundConfig != null) lastRoundConfig = auditRoundConfig
            }
            val roundConfig = lastRoundConfig?: auditRoundProtoConfig!!

            return if (errs.hasErrors()) Err(errs) else {
                val config = Config(electionInfo!!, auditCreationConfig!!, roundConfig)
                Ok(AuditRecord(topdir, config, contests!!, rounds, countMvrsUsed))
            }
        }

        // reads an AuditRecord, tolerates missing stages
        fun readPartialResult(topdir: String): Result<AuditRecord, ErrorMessages> {
            val errs = ErrorMessages("readPartialResult from '${topdir}'")

            val publisher = Publisher(topdir)
            val electionInfoResult = readElectionInfoJsonFile(publisher.electionInfoFile())
            val electionInfo = if (electionInfoResult.isOk) electionInfoResult.unwrap() else {
                errs.addNested(electionInfoResult.unwrapError())
                null
            }
            if (electionInfo == null) return Err(errs)

            val auditCreationConfigResult = readAuditCreationConfigJsonFile(publisher.auditCreationConfigFile())
            val auditCreationConfig = if (auditCreationConfigResult.isOk) auditCreationConfigResult.unwrap() else {
                AuditCreationConfig(electionInfo.auditType, seed = "12345")
            }

            val auditRoundConfigResult = readAuditRoundConfigJsonFile(publisher.auditRoundProtoFile())
            val auditRoundProtoConfig = if (auditRoundConfigResult.isOk) auditRoundConfigResult.unwrap() else {
                AuditRoundConfig(SimulationControl(), ContestSampleControl(), ClcaConfig())
            }

            val contestsResults = readContestsJsonFile(publisher.contestsFile())
            val contests = if (contestsResults.isOk) contestsResults.unwrap()  else {
                errs.addNested(contestsResults.unwrapError())
                null
            }
            if (errs.hasErrors()) return Err(errs)

            var countMvrsUsed = 0

            var lastRoundConfig: AuditRoundConfig? = null
            var prevAuditRound : AuditRound? = null
            val rounds = mutableListOf<AuditRound>()
            for (roundIdx in 1..publisher.currentRound()) {
                val samplePrnsResult = readSamplePrnsJsonFile(publisher.samplePrnsFile(roundIdx))
                val samplePrns = if (samplePrnsResult.isOk) samplePrnsResult.unwrap() else {
                    errs.addNested(samplePrnsResult.unwrapError())
                    null
                }
                if (errs.hasErrors()) return Err(errs)

                // AuditStateFile doesnt exist until audit is run
                val auditStateFile = publisher.auditFile(roundIdx)
                if (Files.exists(Path.of(auditStateFile))) {
                    val auditRound = readAuditRoundJsonFile(
                        auditStateFile,
                        contests!!,
                        samplePrns!!,
                        prevAuditRound,
                    )
                    if (auditRound.isOk) {
                        prevAuditRound = auditRound.unwrap() as AuditRound
                        rounds.add(prevAuditRound)
                        countMvrsUsed += prevAuditRound.newmvrs
                    } else {
                        errs.addNested(auditRound.unwrapError())
                    }
                } else {
                    val auditEstFile = publisher.auditEstFile(roundIdx)
                    if (Files.exists(Path.of(auditEstFile))) {
                        val auditEstRound = readAuditRoundJsonFile(
                            auditEstFile,
                            contests!!,
                            samplePrns!!,
                            prevAuditRound,
                        )
                        if (auditEstRound.isOk) {
                            prevAuditRound = auditEstRound.unwrap() as AuditRound
                            rounds.add(auditEstRound.unwrap() as AuditRound)
                            countMvrsUsed += prevAuditRound.newmvrs  // nonzero ?

                        } else {
                            errs.addNested(auditEstRound.unwrapError())
                        }
                    }
                }

                // new way of storing config
                // readAuditRoundConfigJsonFile(filename: String): Result<AuditRoundConfig, ErrorMessages>
                val auditRoundConfigResult = readAuditRoundConfigJsonFile(publisher.auditRoundConfigFile(roundIdx))
                val auditRoundConfig = if (auditRoundConfigResult.isOk) auditRoundConfigResult.unwrap() else {
                    errs.addNested(auditRoundConfigResult.unwrapError())
                    null
                }
                if (auditRoundConfig != null) lastRoundConfig = auditRoundConfig
            }
            val roundConfig = lastRoundConfig?: auditRoundProtoConfig!!

            return if (errs.hasErrors()) Err(errs) else {
                val config = Config(electionInfo!!, auditCreationConfig!!, roundConfig)
                Ok(AuditRecord(topdir, config, contests!!, rounds, countMvrsUsed).setPartial())
            }
        }
    }
}
