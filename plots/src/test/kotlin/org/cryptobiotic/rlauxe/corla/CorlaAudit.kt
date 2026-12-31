package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.betting.ClcaSamplerErrorTracker
import org.cryptobiotic.rlauxe.betting.TestH0Result
import org.cryptobiotic.rlauxe.co.corla.Corla
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.estimate.*
import org.cryptobiotic.rlauxe.util.OnlyTask
import org.cryptobiotic.rlauxe.estimate.simulateCvrsFromMargin
import org.cryptobiotic.rlauxe.workflow.*

// TODO Corla uses all the mechanism of rlauxe execpt the RiskMeasuringFn
//      is that what Corla java library does ?
class CorlaSingleRoundAuditTaskGenerator(
    val Nc: Int,
    val margin: Double,
    val underVotePct: Double,
    val phantomPct: Double,
    val mvrsFuzzPct: Double,
    val parameters : Map<String, Any>,
    val auditConfig: Config? = null,
    val nSimTrials: Int = 100,
    val quiet: Boolean = true,
    val p2flips: Double? = null,
    val p1flips: Double? = null,
): ContestAuditTaskGenerator {
    override fun name() = "CorlaSingleRoundAuditTaskGenerator"

    override fun generateNewTask(): ClcaSingleRoundWorkflowTask {
        val useConfig = auditConfig ?: Config.from(AuditType.CLCA, nsimTrials = nSimTrials)

        val (cu, testCvrs) = simulateCvrsFromMargin(
            Nc = Nc,
            margin,
            undervotePct = underVotePct,
            phantomPct = phantomPct
        )
        val testMvrs = if (p2flips != null || p1flips != null)
            makeFlippedMvrs(testCvrs, Nc, p2flips, p1flips)
        else
            makeFuzzedCvrsForClca(listOf(cu.contest.info()), testCvrs, mvrsFuzzPct, "corla")

        val manager = MvrManagerForTesting(testCvrs, testMvrs, useConfig.createPrng())
        val clcaWorkflow = WorkflowTesterClca(useConfig, listOf(cu.contest), emptyList(), manager, manager)

        return ClcaSingleRoundWorkflowTask(
            name(),
            clcaWorkflow,
            auditor = CorlaAuditor(),
            testMvrs,
            parameters + mapOf("mvrsFuzzPct" to mvrsFuzzPct, "phantomPct" to phantomPct),
        )
    }
}

// not used
class CorlaContestAuditTaskGenerator(
    val Nc: Int,
    val margin: Double,
    val underVotePct: Double,
    val phantomPct: Double,
    val mvrsFuzzPct: Double,
    val parameters : Map<String, Any>,
    val auditConfigIn: Config? = null,
    val clcaConfigIn: ClcaConfig? = null,
    val p2flips: Double? = null,
): ContestAuditTaskGenerator {
    override fun name() = "CorlaWorkflowTaskGenerator"

    override fun generateNewTask(): SingleContestAuditTask {
        val auditConfig = auditConfigIn ?: Config.from(AuditType.CLCA, nsimTrials = 10, fuzzMvrs=mvrsFuzzPct)

        val (cu, testCvrs) = simulateCvrsFromMargin(
            Nc = Nc,
            margin,
            undervotePct = underVotePct,
            phantomPct = phantomPct
        )
        val testMvrs =  if (p2flips != null) makeFlippedMvrs(testCvrs, Nc, p2flips, 0.0) else
            makeFuzzedCvrsForClca(listOf(cu.contest.info()), testCvrs, mvrsFuzzPct)

        val clcaWorkflow = CorlaAudit(
            auditConfig,
            listOf(cu.contest as Contest),
            MvrManagerForTesting(testCvrs, testMvrs, auditConfig.createPrng()),
            quiet = true)

        return SingleContestAuditTask(
            "genAuditWithErrorsPlots mvrsFuzzPct = $mvrsFuzzPct",
            clcaWorkflow,
            parameters + mapOf("mvrsFuzzPct" to mvrsFuzzPct, "auditType" to 3.0)
        )
    }
}

class CorlaAudit(
    val auditConfig: Config,
    contestsToAudit: List<Contest>, // the contests you want to audit
    val mvrManagerForTesting: MvrManagerForTesting, // mutable
    val quiet: Boolean = false,
): AuditWorkflow() {
    private val contestsUA: List<ContestWithAssertions>
    private val auditRounds = mutableListOf<AuditRoundIF>()

    init {
        require (auditConfig.auditType == AuditType.CLCA)
        contestsUA = contestsToAudit.map { ContestWithAssertions(it, isClca=true, ).addStandardAssertions() }
    }

    override fun runAuditRound(auditRound: AuditRound, onlyTask: OnlyTask?, quiet: Boolean): Boolean  {
        val complete = runClcaAuditRound(auditConfig, auditRound, mvrManagerForTesting, auditRound.roundIdx,
            auditor = CorlaAuditor()
        )
        auditRound.auditWasDone = true
        auditRound.auditIsComplete = complete
        return complete
    }

    override fun config() =  this.auditConfig
    override fun auditRounds() = auditRounds
    override fun contestsUA(): List<ContestWithAssertions> = contestsUA
    override fun auditManager() = mvrManagerForTesting
    override fun mvrManager() = mvrManagerForTesting
}

/////////////////////////////////////////////////////////////////////////////////

// See ComparisonAudit.riskMeasurement() in colorado-rla us.freeandfair.corla.model
class CorlaAuditor(val quiet: Boolean = true): ClcaAssertionAuditorIF {

    override fun run(
        config: Config,
        contestRound: ContestRound,
        assertionRound: AssertionRound,
        samplerTracker: ClcaSamplerErrorTracker,
        roundIdx: Int,
    ): TestH0Result {
        val contestUA = contestRound.contestUA
        val cassertion = assertionRound.assertion as ClcaAssertion
        val cassorter = cassertion.cassorter

        // Corla(val N: Int, val riskLimit: Double, val reportedMargin: Double, val noerror: Double,
        //    val p1: Double, val p2: Double, val p3: Double, val p4: Double): RiskTestingFn
        val testFn = Corla(
            N = contestUA.Npop,
            riskLimit = contestRound.auditorWantRisk ?: config.riskLimit,
            reportedMargin = cassertion.assorter.dilutedMargin(),
            noerror = cassorter.noerror(),
            p1 = 0.0, p2 = 0.0, p3 = 0.0, p4 = 0.0, // TODO
        )

        val testH0Result = testFn.testH0(samplerTracker.nmvrs(), terminateOnNullReject = true) { samplerTracker.sample() }
        val samplesNeeded = testH0Result.sampleCount

        assertionRound.auditResult = AuditRoundResult(
            roundIdx,
            nmvrs = samplerTracker.nmvrs(),
            plast = testH0Result.pvalueLast,
            pmin = testH0Result.pvalueMin,
            samplesUsed = samplesNeeded,
            status = testH0Result.status,
            clcaErrorTracker = samplerTracker.clcaErrorTracker,
            firstBet = testH0Result.firstBet,
        )

        if (!quiet) println(" ${contestUA.name} ${assertionRound.auditResult}")
        // println("corla ${samplerTracker.measuredClcaErrorCounts().show()}")
        return testH0Result
    }
}