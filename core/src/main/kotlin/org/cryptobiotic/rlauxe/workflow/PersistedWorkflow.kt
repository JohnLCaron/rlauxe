package org.cryptobiotic.rlauxe.workflow

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.util.OnlyTask
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecordIF
import org.cryptobiotic.rlauxe.persist.CompositeAuditRecord
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.json.writeAuditRoundConfigJsonFile
import org.cryptobiotic.rlauxe.persist.json.writeAuditRoundJsonFile
import org.cryptobiotic.rlauxe.persist.json.writeSamplePrnsJsonFile
import org.cryptobiotic.rlauxe.strata.Stratum

/** AuditWorkflow with persistent state. */
class PersistedWorkflow(
    val auditRecord: AuditRecordIF,
    val mvrWrite: Boolean = true, // skip writing when doing RunRoundAgain
): AuditWorkflow() {
    val publisher = Publisher(auditRecord.topdir)

    private val config: Config
    private val auditContests: List<ContestWithAssertions>
    private val auditRounds = mutableListOf<AuditRoundIF>()
    private val auditManager: AuditManager
    private val mvrManager: MvrManager
    private val mvrSource: MvrSource

    init {
        config = auditRecord.config
        mvrSource = config.election.mvrSource
        // skip contests that have been removed
        auditContests = auditRecord.contests.filter { it.preAuditStatus == TestH0Status.InProgress } // note InProgress only
        auditRounds.addAll(auditRecord.rounds)

        auditManager = when {
            (auditRecord is CompositeAuditRecord) -> CompositeAuditManager(auditRecord, config, auditContests)
            (mvrSource == MvrSource.testClcaSimulated) -> PersistedAuditManagerSimulated(auditRecord as AuditRecord)
            else -> PersistedAuditManager(auditRecord as AuditRecord, mvrWrite=mvrWrite)
        }
        mvrManager = auditManager as MvrManager
    }

    override fun config() =  this.config
    override fun auditManager() = auditManager
    override fun mvrManager() = mvrManager

    override fun auditRounds() = auditRounds
    override fun contestsUA(): List<ContestWithAssertions> = auditContests
    override fun strata(): List<Stratum>? {
        return if (auditRecord is CountyAuditRecord) auditRecord.strata else null
    }

    override fun startNewRound(quiet: Boolean, onlyTask: OnlyTask?, auditorMaxNewMvrs: Int?): AuditRound {
        val nextRound = super.startNewRound(quiet, onlyTask, auditorMaxNewMvrs)

        if (nextRound.samplePrns.isEmpty()) {
            logger.warn {"There are no samples chosen for round ${nextRound.roundIdx}"}
        }

        // heres where we limit the number of samples we are willing to audit
        val riskMeasuringSampleLimit = config.creation.riskMeasuringSampleLimit
        if (riskMeasuringSampleLimit != null && nextRound.samplePrns.size > riskMeasuringSampleLimit) {
            nextRound.samplePrns = nextRound.samplePrns.subList(0, riskMeasuringSampleLimit)
        }

        val auditRoundConfig = config.round
        val errs = writeAuditRoundConfigJsonFile(auditRoundConfig, publisher.auditRoundConfigFile(nextRound.roundIdx))
        if (errs.hasErrors()) throw RuntimeException(errs.toString())
        logger.info {"startNewRound writeAuditRoundConfig to ${publisher.auditRoundConfigFile(nextRound.roundIdx)}"}

        val errs2 = writeAuditRoundJsonFile(nextRound, publisher.auditEstFile(nextRound.roundIdx))
        if (errs2.hasErrors()) throw RuntimeException(errs2.toString())
        logger.info {"startNewRound writeAuditEstimation to ${publisher.auditEstFile(nextRound.roundIdx)}"}

        val errs3 = writeSamplePrnsJsonFile(nextRound.samplePrns, publisher.samplePrnsFile(nextRound.roundIdx))
        if (errs3.hasErrors()) throw RuntimeException(errs.toString())
        logger.info {"startNewRound ${nextRound.samplePrns.size} samplePrns written to ${publisher.samplePrnsFile(nextRound.roundIdx)}"}

        // TODO what if we wrote mvrs as part of startNewRound instead of runAuditRound ??
        //   in a real audit, need to set the real mvrs externally with EnterMvrsCli, which calls auditRecord.enterMvrs(mvrs)
        //   in a test audit, the test mvrs are generated from the cardManifest, with optional fuzzing
        if (auditManager is PersistedAuditManagerSimulated) {
            val sampledMvrs = auditManager.setMvrsForRoundIdx(nextRound.roundIdx)
            logger.info {"  added ${sampledMvrs.size} mvrs to mvrManager"}
        }

        return nextRound
    }

    override fun runAuditRound(auditRound: AuditRound, onlyTask: OnlyTask?, quiet: Boolean): Boolean  { // return complete
        val roundIdx = auditRound.roundIdx

        /*   in a real audit, need to set the real mvrs externally with EnterMvrsCli, which calls auditRecord.enterMvrs(mvrs)
        //   in a test audit, the test mvrs are generated from the cardManifest, with optional fuzzing
        if (mvrManager is PersistedMvrManagerSimulated) {
            val sampledMvrs = mvrManager.setMvrsForRoundIdx(roundIdx)
            logger.info {"  added ${sampledMvrs.size} mvrs to mvrManager"}
        }  */

        val complete =  when (config.auditType) {
            AuditType.CLCA -> runClcaAuditRound(config, auditRound, mvrManager, auditRound.roundIdx,
                auditor = ClcaAssertionAuditor(quiet), onlyTask=onlyTask)
            AuditType.ONEAUDIT -> runClcaAuditRound(config, auditRound, mvrManager, auditRound.roundIdx,
                auditor = OneAuditAssertionAuditor(auditManager().pools()!!, quiet), onlyTask=onlyTask, )
            AuditType.POLLING -> runPollingAuditRound(config, auditRound, mvrManager, auditRound.roundIdx)
        }

        auditRound.auditWasDone = true
        auditRound.auditIsComplete = complete

        val errs = writeAuditRoundJsonFile(auditRound, publisher.auditFile(roundIdx))
        if (errs.hasErrors()) {
            logger.error { "saveAuditRound to ${publisher.auditFile(roundIdx)} failed\n$errs" }
            return false
        } else {
            logger.info { "runAuditRound writeAuditState to '${publisher.auditFile(roundIdx)}'"}
            return complete
        }
    }

    override fun toString(): String {
        return "PersistentWorkflow(topdir='${auditRecord.topdir}', mode=$mvrSource, mvrManager=${auditManager.javaClass.simpleName})"
    }

    companion object {
        private val logger = KotlinLogging.logger("PersistedWorkflow")

        fun readFrom(location: String): PersistedWorkflow? {
            val auditRecord = AuditRecord.read(location)
            return if (auditRecord == null) null
            else PersistedWorkflow(auditRecord as AuditRecord) // TODO CompositeRecord
        }
    }
}
