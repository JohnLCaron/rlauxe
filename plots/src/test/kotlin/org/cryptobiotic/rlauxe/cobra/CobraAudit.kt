package org.cryptobiotic.rlauxe.cobra

import org.cryptobiotic.rlauxe.betting.BettingMart
import org.cryptobiotic.rlauxe.betting.ClcaErrorCounts
import org.cryptobiotic.rlauxe.betting.ClcaSamplerErrorTracker
import org.cryptobiotic.rlauxe.betting.GeneralAdaptiveBetting
import org.cryptobiotic.rlauxe.betting.TestH0Result
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.estimate.*
import org.cryptobiotic.rlauxe.util.OnlyTask
import org.cryptobiotic.rlauxe.util.*
import org.cryptobiotic.rlauxe.workflow.*

class CobraSingleRoundAuditTaskGenerator(
    val Nc: Int,
    val reportedMean: Double,
    val p2oracle: Double,
    val p2prior: Double,
    val parameters: Map<String, Any>,
    val auditConfig: Config,
    val quiet: Boolean = true,
) : ContestAuditTaskGenerator {
    override fun name() = "CobraSingleRoundAuditTaskGenerator"

    override fun generateNewTask(): ClcaSingleRoundWorkflowTask {
        // the cvrs get generated with the reportedMeans.
        val testCvrs = makeCvrsByExactMean(Nc, reportedMean)

        val info = ContestInfo(
            name = "AvB",
            id = 0,
            choiceFunction = SocialChoiceFunction.PLURALITY,
            candidateNames = listToMap("A", "B"),
        )
        val contest = makeContestFromCvrs(info, testCvrs)

        // TODO: chicken or the egg
        val cobraWorkflow1 = CobraAudit(auditConfig, listOf(contest), MvrManagerForTesting(testCvrs, testCvrs, auditConfig.createPrng()), p2prior)
        val contestUA: ContestWithAssertions = cobraWorkflow1.contestsUA().first()
        val cassorter = contestUA.clcaAssertions.first().cassorter

        // then the mvrs are generated with over/understatement errors, which means the cvrs overstate the winner's margin.
        val sampler = ClcaAttackSampler(testCvrs, cassorter, p2 = p2oracle, withoutReplacement = true)
        val mvrs = sampler.mvrs

        // maybe bogus
        val cobraWorkflow2 = CobraAudit(auditConfig, listOf(contest),
            MvrManagerForTesting(testCvrs, sampler.mvrs, auditConfig.createPrng()),
            p2prior)

        return ClcaSingleRoundWorkflowTask(
            name(),
            cobraWorkflow2,
            auditor = AuditCobraAssertion(p2prior),
            mvrs,
            parameters + mapOf("p2oracle" to p2oracle, "p2prior" to p2prior),
        )
    }
}

class CobraAudit(
    val auditConfig: Config,
    contestsToAudit: List<Contest>, // the contests you want to audit
    val mvrManagerForTesting: MvrManagerForTesting, // mutable
    val p2prior: Double,
) : AuditWorkflow() {
    private val contestsUA: List<ContestWithAssertions>
    private val auditRounds = mutableListOf<AuditRoundIF>()

    init {
        require(auditConfig.auditType == AuditType.CLCA)
        contestsUA = contestsToAudit.map { ContestWithAssertions(it, isClca = true,).addStandardAssertions() }
    }

    override fun runAuditRound(auditRound: AuditRound, onlyTask: OnlyTask?, quiet: Boolean): Boolean  {
        val complete = runClcaAuditRound(auditConfig, auditRound, mvrManagerForTesting, auditRound.roundIdx,
            auditor = AuditCobraAssertion(p2prior)
        )
        auditRound.auditWasDone = true
        auditRound.auditIsComplete = complete
        return complete
    }

    override fun config() = this.auditConfig
    override fun auditRounds() = auditRounds
    override fun contestsUA(): List<ContestWithAssertions> = contestsUA
    override fun auditManager() = mvrManagerForTesting
    override fun mvrManager() = mvrManagerForTesting
}

/////////////////////////////////////////////////////////////////////////////////
// theres no apparent difference with regular ClcaAssertionAuditor

class AuditCobraAssertion(
    val p2prior: Double, // apriori rate of 2-vote overstatements
) : ClcaAssertionAuditorIF {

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
        val clcaConfig = config.round.clcaConfig!!

        val totalSamples = contestUA.Npop
        val p2count = roundToClosest(p2prior * totalSamples) // TODO Note losing precision on the rate; make alternate constructor
        val aprioriCounts = ClcaErrorCounts(mapOf(0.0 to p2count), totalSamples, cassorter.noerror(), cassorter.assorter.upperBound())

        val betFun = GeneralAdaptiveBetting(
            Npop = contestUA.Npop,
            aprioriErrorRates = aprioriCounts.clcaErrorRates(),
            nphantoms = contestUA.Nphantoms,
            maxLoss = clcaConfig.maxLoss,
            oaAssortRates = null,
            d = clcaConfig.d,
        )

        val testFn = BettingMart(
            bettingFn = betFun,
            N = contestUA.Npop,
            sampleUpperBound = cassorter.upperBound(),
            withoutReplacement = true,
            tracker = samplerTracker,
        )

        val testH0Result = testFn.testH0(samplerTracker.nmvrs(), terminateOnNullReject = true) { samplerTracker.sample() }
        val samplesNeeded = testH0Result.sampleCount

        assertionRound.auditResult = AuditRoundResult(
            roundIdx,
            nmvrs = samplerTracker.nmvrs(),
            // countCvrsUsedInAudit = sampleTracker.countCvrsUsedInAudit(),
            plast = testH0Result.pvalueLast,
            pmin = testH0Result.pvalueMin,
            samplesUsed = samplesNeeded,
            status = testH0Result.status,
            clcaErrorTracker = samplerTracker.clcaErrorTracker,
            firstBet = testH0Result.firstBet,
        )

        // println(" ${contest.info.name} ${assertionRound.auditResult}")
        return testH0Result
    }
}