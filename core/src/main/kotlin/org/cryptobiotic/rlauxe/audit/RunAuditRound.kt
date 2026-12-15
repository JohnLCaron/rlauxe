package org.cryptobiotic.rlauxe.audit

import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.GeneralAdaptiveBetting
import org.cryptobiotic.rlauxe.estimate.chooseSamples
import org.cryptobiotic.rlauxe.util.OnlyTask
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecordIF
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.json.writeAuditRoundJsonFile
import org.cryptobiotic.rlauxe.persist.json.writeSamplePrnsJsonFile
import org.cryptobiotic.rlauxe.persist.validateOutputDirOfFile
import org.cryptobiotic.rlauxe.util.ErrorMessages
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.verify.VerifyAuditRoundCommitment
import org.cryptobiotic.rlauxe.workflow.PersistedMvrManager
import org.cryptobiotic.rlauxe.workflow.PersistedWorkflow
import java.nio.file.Files.notExists
import java.nio.file.Path

private val logger = KotlinLogging.logger("RunAuditRound")

// called from cli and rlauxe-viewer
fun runRound(inputDir: String, onlyTask: OnlyTask? = null, auditorMaxNewMvrs: Int? = null): AuditRoundIF? {
    val roundResult = runRoundResult(inputDir, onlyTask, auditorMaxNewMvrs)
    if (roundResult.isErr) {
        logger.error{"runRoundResult failed ${roundResult.component2()}"}
        return null
    }
    return roundResult.unwrap()
}

// run one round and get ready to run the next round; or get ready to run the first round.
fun runRoundResult(topdir: String, onlyTask: OnlyTask? = null, auditorMaxNewMvrs: Int? = null): Result<AuditRoundIF, ErrorMessages> {
    val errs = ErrorMessages("runRoundResult")

    try {
        if (notExists(Path.of(topdir))) {
            return errs.add( "directory $topdir does not exist" )
        }
        val auditRecord = AuditRecord.read(topdir)
        if (auditRecord == null) {
            return errs.add("directory '$topdir' does not contain an audit record")
        }
        require(auditRecord is AuditRecord) // TODO

        val workflow = PersistedWorkflow(auditRecord)
        var roundIdx = 0
        var complete = false
        var auditWasRun = false

        if (workflow.auditRounds().isEmpty()) {
            return startFirstRound(topdir, onlyTask, auditorMaxNewMvrs)

        } else {
            // run the audit on the last round, if it wasnt done
            val lastRound = workflow.auditRounds().last()
            roundIdx = lastRound.roundIdx

            if (!lastRound.auditWasDone) {
                logger.info { "Start runAuditRound ${lastRound.roundIdx}" }
                val roundStopwatch = Stopwatch()
                // run the audit for this round
                complete = workflow.runAuditRound(lastRound as AuditRound, onlyTask)
                auditWasRun = true
                logger.info { "End runAuditRound ${lastRound.roundIdx} complete=$complete took ${roundStopwatch}" }

            } else {
                complete = lastRound.auditIsComplete
            }
        }

        // on a risk measuring audit, we dont want to do the next estimation round automatically, wait for explicit call.
        val waitOnRisk = auditRecord.config.creation.isRiskMeasuringAudit() && auditWasRun

        // start a new round by estimating the mvrs needed
        if (!complete && !waitOnRisk ) {
            roundIdx++

            // start next round and estimate sample sizes
            logger.info { "Start startNewRound $roundIdx using ${workflow}" }
            val roundStopwatch = Stopwatch()
            val nextRound = workflow.startNewRound(quiet = false, onlyTask, auditorMaxNewMvrs)

            // get matching mvrs if needed
            if (!nextRound.auditIsComplete && auditRecord.config.election.mvrSource == MvrSource.testPrivateMvrs) {
                val publisher = auditRecord.publisher
                val ncards = workflow.writeMvrsForRound(roundIdx)
                logger.info{"writeMvrsForRound ${ncards} cards to ${publisher.sampleMvrsFile(roundIdx)}"}
            }
            logger.info { "End startNewRound $roundIdx took ${roundStopwatch}: ${nextRound.show()}" }

            return Ok(nextRound)

        } else {
            val lastRound = workflow.auditRounds().last()
            logger.info { "runRound ${lastRound.roundIdx} complete = $complete" }
            return Ok(lastRound)
        }

    } catch (t: Throwable) {
        logger.error(t) { "runRoundResult Exception" }
        return errs.add( t.message ?: t.toString())
    }
}

fun runAllRoundsAndVerify(topdir: String, maxRounds:Int=7, verify:Boolean = true): Boolean {
    println("============================================================")
    var done = false
    var lastRound: AuditRoundIF? = null

    while (!done) {
        lastRound = runRound(inputDir = topdir)
        if (lastRound == null) return false
        done = lastRound.auditIsComplete || lastRound.roundIdx > maxRounds
        GeneralAdaptiveBetting.showCounts("round $lastRound")
    }

    if (lastRound != null) {
        println("nrounds = ${lastRound.roundIdx} nmvrs = ${lastRound.nmvrs} topdir=$topdir")
    } else {
        println("runAllRoundsAndVerify failed in $topdir")
        return false
    }

    println("============================================================")

    if (verify) {
        val verifyRound = VerifyAuditRoundCommitment(topdir).verify()
        if (verifyRound.hasErrors) {
            println()
            print(verifyRound)
            logger.error { "runAllRoundsAndVerify VerifyAuditRoundCommitment failed: ${verifyRound}" }
        }
        return (!verifyRound.hasErrors)
    }
    return true
}

// for testing
fun resampleAndSaveResults(topdir: String): Boolean {
    val auditRecord = AuditRecord.read(topdir)!! as AuditRecord
    return resampleAndSaveResults(auditRecord, auditRecord.rounds.last())
}

// for viewer
fun resampleAndSaveResults(auditRecord: AuditRecord, lastRound: AuditRound): Boolean {
    try {
        val mvrManager = PersistedMvrManager(auditRecord)

        // resample
        val previousSamples = auditRecord.rounds.previousSamplePrns(lastRound.roundIdx)
        chooseSamples(auditRecord.config.sampling, lastRound, mvrManager.samplingCards(), previousSamples)

        // writeAuditState
        val publisher = auditRecord.publisher
        val errs = writeAuditRoundJsonFile(lastRound, publisher.auditEstFile(lastRound.roundIdx))
        if (errs.hasErrors()) throw RuntimeException(errs.toString())
        logger.info {"resampleAndSaveResults writeAuditEstimation to ${publisher.auditEstFile(lastRound.roundIdx)}"}

        // TODO maybe write prns as (prns, poolId/countyId)) ??
        val errs2 = writeSamplePrnsJsonFile(lastRound.samplePrns, publisher.samplePrnsFile(lastRound.roundIdx))
        if (errs2.hasErrors()) throw RuntimeException(errs2.toString())
        logger.info {"resampleAndSaveResults wrote ${lastRound.samplePrns.size} samplePrns written to ${publisher.samplePrnsFile(lastRound.roundIdx)}"}

        // TODO move this back to workflow.runAuditRound (probably) to speed this up
        // write matching mvrs if needed
        val workflow = PersistedWorkflow(auditRecord)
        if (auditRecord.config.election.mvrSource == MvrSource.testPrivateMvrs) {
            val ncards = workflow.writeMvrsForRound(lastRound.roundIdx)
            logger.info{"resampleAndSaveResults writeMvrsForRound ${ncards} cards to ${publisher.sampleMvrsFile(lastRound.roundIdx)}"}
        }
        return true

    } catch (t: Throwable) {
        logger.error(t) { "runRoundResult Exception" }
        return false
    }
}

// for viewer
fun saveAuditRound(auditRecord: AuditRecordIF, lastRound: AuditRoundIF): Boolean {
    try {
        // writeAuditState
        val publisher = Publisher(auditRecord.topdir)
        val filename = publisher.auditEstFile(lastRound.roundIdx)
        val errs = writeAuditRoundJsonFile(lastRound, filename)
        if (errs.hasErrors()) {
            logger.error { "saveAuditRound to ${filename} failed\n$errs" }
            return false
        } else {
            logger.info { "saveAuditRound to ${filename}" }
            return true
        }

    } catch (t: Throwable) {
        logger.error(t) { "runRoundResult Exception" }
        return false
    }
}
