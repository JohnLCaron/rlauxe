package org.cryptobiotic.rlauxe.workflow

import org.cryptobiotic.rlauxe.irv.simulateRaireTestContest

class RaireContestAuditTaskGenerator(
    val Nc: Int,
    val margin: Double,
    val underVotePct: Double,
    val phantomPct: Double,
    val mvrsFuzzPct: Double,
    val parameters : Map<String, Any>,
    val config: Config? = null,
    val nSimTrials: Int = 100,
    ): ContestAuditTaskGenerator {

    override fun name() = "RaireWorkflowTaskGenerator"

    override fun generateNewTask(): SingleContestAuditTask {
        val useConfig = config ?: Config.from( AuditType.CLCA, nsimTrials = nSimTrials, fuzzMvrs = mvrsFuzzPct)

        val (rcontest, testCvrs) = simulateRaireTestContest(
            N = Nc,
            contestId = 111,
            ncands = 4,
            minMargin = margin,
            undervotePct = underVotePct,
            phantomPct = phantomPct,
            quiet = true,
        )
        val testMvrs = makeFuzzedCvrsForClca(listOf(rcontest.contest.info()), testCvrs, mvrsFuzzPct) // this will fail
        val manager = MvrManagerForTesting(cvrs=testCvrs, mvrs=testMvrs, useConfig.createPrng())
        val clca = WorkflowTesterClca(
            useConfig, emptyList(), listOf(rcontest),
            manager, manager,
        )
        return SingleContestAuditTask(
            name(),
            clca,
            // testMvrs,
            parameters + mapOf("mvrsFuzzPct" to mvrsFuzzPct, "auditType" to 4.0)
        )
    }
}

// Do the audit in a single round, dont use estimateSampleSizes
class RaireSingleRoundAuditTaskGenerator(
    val Nc: Int,
    val margin: Double,
    val underVotePct: Double,
    val phantomPct: Double,
    val mvrsFuzzPct: Double,
    val parameters : Map<String, Any>,
    val auditConfig: Config? = null,
    val nSimTrials: Int = 100,
): ContestAuditTaskGenerator {

    override fun name() = "ClcaSingleRoundAuditTaskGenerator"

    override fun generateNewTask(): ClcaSingleRoundWorkflowTask {
        val useConfig = auditConfig ?: Config.from(AuditType.CLCA, nsimTrials = nSimTrials)

        val (rcontest, testCvrs) = simulateRaireTestContest(
            N = Nc,
            contestId = 111,
            ncands = 4,
            minMargin = margin,
            undervotePct = underVotePct,
            phantomPct = phantomPct,
            quiet = true,
        )
        val testMvrs = makeFuzzedCvrsForClca(listOf(rcontest.contest.info()), testCvrs, mvrsFuzzPct) // this will fail
        val manager = MvrManagerForTesting(testCvrs, testMvrs, useConfig.createPrng())
        val raireAudit = WorkflowTesterClca(useConfig, emptyList(), listOf(rcontest), manager, manager)

        return ClcaSingleRoundWorkflowTask(
            name(),
            raireAudit,
            auditor = ClcaAssertionAuditor(),
            testMvrs,
            parameters + mapOf("mvrsFuzzPct" to mvrsFuzzPct, "phantomPct" to phantomPct),
        )
    }
}
