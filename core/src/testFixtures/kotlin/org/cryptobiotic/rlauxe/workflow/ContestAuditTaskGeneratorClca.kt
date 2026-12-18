package org.cryptobiotic.rlauxe.workflow

import org.cryptobiotic.rlauxe.audit.*
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.estimate.*
import org.cryptobiotic.rlauxe.util.ConcurrentTask
import kotlin.math.max

// Simulate single Contest, do regular audit
class ClcaContestAuditTaskGenerator(
    val name: String,
    val Nc: Int,
    val margin: Double,
    val underVotePct: Double,
    val phantomPct: Double,
    val mvrsFuzzPct: Double,
    val parameters : Map<String, Any>,
    val config: Config? = null,
    val Npop: Int = Nc,
    val nSimTrials: Int = 100,
): ContestAuditTaskGenerator {
    override fun name() = name

    override fun generateNewTask(): SingleContestAuditTask {
        val useConfig = config ?: Config.from( AuditType.CLCA, nsimTrials = nSimTrials, fuzzMvrs=mvrsFuzzPct)

        var (cu, testCvrs) = simulateCvrsFromMargin(
            Nc = Nc,
            margin,
            undervotePct = underVotePct,
            phantomPct = phantomPct
        )
        var testMvrs = makeFuzzedCardsForClca(listOf(cu.contest.info()), testCvrs, mvrsFuzzPct)

        // was if (!useConfig.hasStyle && Npop > Nc) {
        if (Npop > Nc) { // TODO test this
            val otherContestId = 42
            val otherCvrs = List<AuditableCard>(Npop - Nc) { makeUndervoteForContest(otherContestId) }
            testCvrs = testCvrs + otherCvrs
            testMvrs = testMvrs + otherCvrs
        }

        val clcaWorkflow = WorkflowTesterClca(useConfig, listOf(cu.contest), emptyList(),
            MvrManagerForTesting(testCvrs, testMvrs, prng=useConfig.createPrng()))

        return SingleContestAuditTask(
            name(),
            clcaWorkflow,
            parameters
        )
    }
}

/** make a Cvr undervote (no votes) for contest contestId */
fun makeUndervoteForContest(contestId: Int, name:String?=null): AuditableCard {
    val votes = mutableMapOf<Int, IntArray>()
    votes[contestId] = IntArray(0)
    return AuditableCard.fromCvr(name?:"other", votes)
}

// Simulate single Contest, do one-round CLCA audit
class ClcaSingleRoundAuditTaskGenerator(
    val Nc: Int,
    val margin: Double,
    val underVotePct: Double,
    val phantomPct: Double,
    val mvrsFuzzPct: Double?,
    val parameters : Map<String, Any>,
    val config: Config? = null,
    val quiet: Boolean = true,
    val p2flips: Double? = null,  // used in attack
    val p1flips: Double? = null,
): ContestAuditTaskGenerator {
    var countGeneratedTasks = 0

    override fun name() = "ClcaSingleRoundAuditTaskGenerator margin=$margin"

    override fun generateNewTask(): ClcaSingleRoundWorkflowTask {
        val useConfig = config ?: Config.from(AuditType.CLCA)

        val (cu, testCvrs) = simulateCvrsFromMargin(
            Nc = Nc,
            margin,
            undervotePct = underVotePct,
            phantomPct = phantomPct
        )
        val testMvrs =  if (p2flips != null || p1flips != null) {
            makeFlippedMvrs(testCvrs, Nc, p2flips, p1flips)
        } else {
            makeFuzzedCardsForClca(listOf(cu.contest.info()), testCvrs, mvrsFuzzPct ?: 0.0)
        }

        //val nphantoms = testCvrs.count { it.phantom }
        //println("ClcaSingleRoundAuditTaskGenerator $countGeneratedTasks phantomPct=$phantomPct nphantoms = $nphantoms")
        countGeneratedTasks++ // multithreaded?

        // TODO not adding the Nbs...
        val clcaWorkflow = WorkflowTesterClca(useConfig, listOf(cu.contest), emptyList(),
            MvrManagerForTesting(testCvrs, testMvrs, prng=useConfig.createPrng()))

        /* make sure margins are below 0
        if (p2flips != null || p1flips != null) {
            val contestUA = clcaWorkflow.contestsUA().first() //  theres only one
            val minAssertion = contestUA.minClcaAssertion()!!
            val assorter = minAssertion.assorter
            val mvrMargin = assorter.calcAssorterMargin(contestUA.id, testMvrs, usePhantoms = true)
            if (mvrMargin >= 0.0) {
                println("ERROR: mvrMargin = $mvrMargin >= 0")
            }
        } */

        return ClcaSingleRoundWorkflowTask(
            name(),
            clcaWorkflow,
            auditor = ClcaAssertionAuditor(),
            testMvrs,
            parameters,
        )
    }
}

// AuditWorkflow is given, audit one contest in a single round
class ClcaSingleRoundWorkflowTask(
    val name: String,
    val workflow: AuditWorkflow,
    val auditor: ClcaAssertionAuditorIF, // can be used for both Clca and OneAudit
    val testMvrs: List<AuditableCard>, // needed for tracking the true margin of the mvrs, for plotting
    val parameters: Map<String, Any> = emptyMap(),
) : ConcurrentTask<WorkflowResult> {

    override fun name() = name

    override fun run(): WorkflowResult {
        val contestRounds = workflow.contestsUA().map {
            val round = ContestRound(it, 1)
            round.maxSampleAllowed = testMvrs.size
            round
        }
        val maxEstMvrs = runClcaSingleRoundAudit(workflow, contestRounds, auditor, parameters)

        val contestRound = contestRounds.first() // theres only one
        val contestUA = contestRound.contestUA
        val minAssertion = contestRound.minAssertion()!!
        val assorter = minAssertion.assertion.assorter
        val mvrMargin = assorter.calcAssorterMargin(contestRound.id, testMvrs, usePhantoms = true)

        return if (minAssertion.auditResult == null) { // TODO why might this be empty?
            WorkflowResult(
                name,
                contestRound.Npop,
                assorter.dilutedMargin(),
                TestH0Status.ContestMisformed,
                0.0, 0.0, 0.0,
                parameters,
            )
        } else {
            val auditResult = minAssertion.auditResult!!
            WorkflowResult(
                name,
                Nc = contestRound.Npop,
                margin = assorter.dilutedMargin(),
                status = auditResult.status,
                nrounds = minAssertion.roundProved.toDouble(),
                samplesUsed = auditResult.samplesUsed.toDouble(),
                nmvrs = maxEstMvrs.toDouble(),
                parameters + auditResult.params,
                failPct = if (auditResult.status != TestH0Status.StatRejectNull) 100.0 else 0.0,
                wtf = (maxEstMvrs - auditResult.samplesUsed) / minAssertion.roundProved.toDouble(),

                mvrMargin=mvrMargin,
                startingRates=null,
                measuredCounts=auditResult.clcaErrorTracker!!.measuredClcaErrorCounts(),
            )
        }
    }
}

// keep this function seperate for testing
fun runClcaSingleRoundAudit(
    workflow: AuditWorkflow,
    contestRounds: List<ContestRound>,
    auditor: ClcaAssertionAuditorIF,
    parameters: Map<String, Any>,
): Int {
    val oneRound = AuditRound(1, contestRounds, samplePrns = emptyList())

    runClcaAuditRound(workflow.config(), oneRound, workflow.mvrManager(), 1,
        auditor = auditor, parameters=parameters)

    var maxEstMvrs = 0
    contestRounds.forEach { contest->
        contest.assertionRounds.forEach { assertion ->
            maxEstMvrs = max( maxEstMvrs, assertion.estMvrs)
        }
    }
    return maxEstMvrs
}


