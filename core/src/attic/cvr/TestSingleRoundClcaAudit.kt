import org.cryptobiotic.rlauxe.audit.*
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.estimate.MultiContestTestData
import org.cryptobiotic.rlauxe.workflow.ClcaAssertionAuditor
import kotlin.test.Test

class TestSingleRoundClcaAudit {
    val config = Config.from(AuditType.CLCA, nsimTrials=10)

    @Test
    fun testClcaSingleRoundAudit() {
        val N = 100000
        val ncontests = 1
        val nbs = 1
        val marginRange= 0.01 .. 0.01
        val underVotePct= 0.02 .. 0.12
        val phantomPct= 0.005
        val phantomRange= phantomPct .. phantomPct
        val testData = MultiContestTestData(ncontests, nbs, N, marginRange =marginRange, underVotePctRange =underVotePct, phantomPctRange =phantomRange)

        val contests: List<Contest> = testData.contests
        println("Start testOneRoundClcaWorkflow $testData")

        // Synthetic cvrs for testing reflecting the exact contest votes, plus undervotes and phantoms.
        val testCvrs = testData.makeCvrsFromContests()
        val testMvrs = testCvrs // TODO no fuzzing

        val workflow = WorkflowTesterClca(config, contests, emptyList(),
            MvrManagerForTesting(testCvrs, testMvrs, config.createPrng()))
        val contestRounds = workflow.contestsUA().map { ContestRound(it, 1) }

        val maxEstMvrs = runClcaSingleRoundAudit(workflow, contestRounds, auditor = ClcaAssertionAuditor(), parameters=emptyMap())


    }

}