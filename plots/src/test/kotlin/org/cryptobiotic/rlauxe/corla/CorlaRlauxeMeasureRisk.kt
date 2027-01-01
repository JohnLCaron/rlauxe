package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.betting.BettingMart
import org.cryptobiotic.rlauxe.betting.ClcaErrorCounts
import org.cryptobiotic.rlauxe.betting.ClcaErrorTracker
import org.cryptobiotic.rlauxe.betting.ClcaSamplerErrorTracker
import org.cryptobiotic.rlauxe.betting.GeneralAdaptiveBetting
import org.cryptobiotic.rlauxe.betting.TrackerImpl
import org.cryptobiotic.rlauxe.betting.estRisk
import org.cryptobiotic.rlauxe.betting.estSampleSize
import org.cryptobiotic.rlauxe.betting.populationMeanIfH0
import org.cryptobiotic.rlauxe.core.AuditableCard
import org.cryptobiotic.rlauxe.core.ClcaAssertion
import org.cryptobiotic.rlauxe.core.ClcaAssorter
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.core.CvrIF
import org.cryptobiotic.rlauxe.estimate.SimulateErrors
import org.cryptobiotic.rlauxe.estimate.simulateCardsFromMargin
import org.cryptobiotic.rlauxe.estimate.simulateCvrsFromMargin
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.noerror
import org.cryptobiotic.rlauxe.util.noerror2margin
import org.cryptobiotic.rlauxe.util.roundToClosest
import org.cryptobiotic.rlauxe.util.roundUp
import org.cryptobiotic.rlauxe.util.sfn
import org.cryptobiotic.rlauxe.util.trunc
import org.cryptobiotic.rlauxe.workflow.AuditType
import org.cryptobiotic.rlauxe.workflow.Config
import org.cryptobiotic.rlauxe.workflow.MvrCardManagerForTesting
import org.cryptobiotic.rlauxe.workflow.MvrManagerForTesting
import org.cryptobiotic.rlauxe.workflow.SingleContestAuditTask
import org.cryptobiotic.rlauxe.workflow.WorkflowTesterClca
import org.cryptobiotic.rlauxe.workflow.makeFuzzedCardsForClca
import org.cryptobiotic.rlauxe.workflow.makeFuzzedCvrsForClca
import java.lang.Math.pow
import kotlin.random.Random
import kotlin.test.Test

class CorlaRlauxeMeasureRisk {

    @Test
    fun test() {
        val nsamples = 102
        val margin = 0.043443504996156804
        val bet = 2.0 / 1.03905
        val gamma = 1.03905
        val alpha = .03
        val noerror = noerror(margin, 1.0)
        println("bet=$bet noerror=$noerror")

        val corla = pValueApproximation(nsamples, margin, gamma, 0, 0)
        val rlauxe = estRisk(100_000, bet, noerror, nsamples)

        println("estRisk rlauxe=$rlauxe corla=$corla diff =${rlauxe-corla}")

        val corla1 = pValueApproximation(nsamples+1, margin, gamma, 1, 0)
        val rlauxe1 = estRisk1(100_000, bet, noerror, nsamples, 1.92483072)
        println("estRisk1 rlauxe=$rlauxe1 corla=$corla1 diff =${rlauxe1-corla1}")

        // testit(nsamples, margin, gamma)
    }

    fun estRisk1(Npop: Int, bet:Double, noerror: Double, nsamples: Int, bet1:Double): Double {
        val tracker = TrackerImpl()
        var Twor = 1.0
        repeat (nsamples) {
            val mj = populationMeanIfH0(N = Npop, withoutReplacement = true, tracker)
            // println("$it $mj diff = ${0.5-mj}")
            val payoff = 1.0 + bet1 * (noerror - mj)
            Twor *= payoff
            tracker.update(noerror)
        }

        val mj = populationMeanIfH0(N = Npop, withoutReplacement = true, tracker)
        val p2o = 1.0 + bet * (0.0 - mj)
        Twor *= p2o
        return 1.0/Twor
    }

    fun testit(nsamples: Int, margin: Double, gamma: Double) {
        val U = 2 * gamma / margin
        val term = (1.0 - 1.0/U)
        val termn = pow(term, nsamples.toDouble())
        val corla = termn

        val bet = 2.0 / gamma
        val noerror = noerror(margin, 1.0)

        val payoff = 1.0 + bet * (noerror - 0.5)
        val Twor = pow(payoff, nsamples.toDouble())
        val rlauxe = 1/Twor

        println("testit rlauxe=$rlauxe corla=$corla diff =${rlauxe-corla}")
    }

    @Test
    fun makeAudit() {
        val margin = .005
        val Nc = 10000
        val errorRate = .002

        val (contestUA, testCvrs) = simulateCardsFromMargin(
            Nc = Nc,
            margin,
            undervotePct = .05,
            phantomPct = 0.0
        )
        val fuzzer = SimulateErrors(errorRate, listOf(contestUA.contest.info()))
        val testMvrs =  testCvrs.map { fuzzer.flipChoices(it) }
        val samplePairs = testMvrs.zip(testCvrs)
        val countDisc = samplePairs.filter { it.first != it.second }.count()
        println("testMvrs = ${testMvrs.size} expect ${testCvrs.size}")
        println("countDisc = $countDisc expect ${Nc*errorRate}")

        val testMvrs2 = makeFuzzedCardsForClca(listOf(contestUA.contest.info()), testCvrs, errorRate)
        val samplePair2 = testMvrs2.zip(testCvrs)
        val countDisc2 = samplePair2.filter { it.first != it.second }.count()
        println("countDisc2 = $countDisc2 expect ${Nc*errorRate}")

        val config = Config.from( AuditType.CLCA, nsimTrials = 10, fuzzMvrs=errorRate)
        val manager = MvrCardManagerForTesting(testCvrs, testMvrs, prng = config.createPrng())
        val clcaWorkflow = WorkflowTesterClca(config, listOf(contestUA.contest), emptyList(), manager, manager)

        val cassertion = contestUA.minClcaAssertion()!!
        val assorter = cassertion.assorter
        val noerror = cassertion.cassorter.noerror()
        val corlaErrorTracker = ClcaErrorTracker(noerror, assorter.upperBound(), Welford(), errorCounts=mutableMapOf())

        val clcaErrorTracker = ClcaErrorTracker(noerror, assorter.upperBound(), Welford(), errorCounts=mutableMapOf())
        val sampleTracker = ClcaSamplerErrorTracker(
            contestUA.id,
            cassertion.cassorter,
            samplePairs,
            clcaErrorTracker,
        )

        runAudit(margin, config, contestUA, sampleTracker, corlaErrorTracker)
    }

    fun runAudit(
        margin: Double,
        config: Config,
        contestUA: ContestWithAssertions,
        samplerTracker: ClcaSamplerErrorTracker,
        corlaErrorTracker: ClcaErrorTracker,
    ) {
        val cassertion = contestUA.minClcaAssertion()!!
        val cassorter = cassertion.cassorter
        val clcaConfig = config.round.clcaConfig!!
        val noerror = cassorter.noerror()

        val totalSamples = contestUA.Npop
        val p2count = roundToClosest(.0025 * totalSamples)
        val aprioriCounts = ClcaErrorCounts(mapOf(0.0 to p2count), totalSamples, noerror, cassorter.assorter.upperBound())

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
        val seq = testFn.setDebuggingSequences()

        val testH0Result =
            testFn.testH0(samplerTracker.nmvrs(), terminateOnNullReject = true) { samplerTracker.sample() }

        var corlaNeeds: Int? = null
        val pvalues = seq.pvalues()

        println("${sfn("idx", 4)},   ${sfn("xs", 8)},   ${sfn("bet", 8)},   ${sfn("payoff", 8)}, ${sfn("Tj", 8)}, ${sfn("pvalue", 8)}, ${sfn("corla", 8)}, ")
        repeat(seq.bets.size) {
            val x = seq.xs[it]
            val disc = if (x != noerror) "*" else " "
            corlaErrorTracker.addSample(x, true)
            val corla = pValueApproximation(corlaErrorTracker.measuredClcaErrorCounts())
            if (corlaNeeds == null && corla < config.riskLimit) corlaNeeds = it + 1

            print("$disc${nfn(it+1, 4)}, ${dfn(x, 8)}, ${dfn(seq.bets[it], 8)}, ${dfn(seq.tjs[it], 8)}")
            print(", ${trunc(seq.testStatistics[it].toString(), 8)}, ${trunc(pvalues[it].toString(), 8)}")
            println(", ${trunc(corla.toString(), 8)}")
        }
        println()
        println(", ${corlaErrorTracker.measuredClcaErrorCounts().show()}")

        val corla = estimateCorla(config.riskLimit, margin, 1.03905, corlaErrorTracker.measuredClcaErrorCounts())
        val rlauxe = estRlauxe(contestUA.Nc, 2.0 / 1.03905, noerror, config.riskLimit, corlaErrorTracker.measuredClcaErrorCounts())
        println("expected noerror = ${rlauxe} actual ${seq.bets.size}")
        println("oracle corla = ${corla} actual ${corlaNeeds}")
    }
}

fun estRlauxe(
    Npop: Int,
    bet: Double = 1.03905,
    noerror: Double,
    alpha: Double,
    errCounts: ClcaErrorCounts
): Int {
    val nsamples = errCounts.totalSamples
    val margin = noerror2margin(errCounts.noerror, errCounts.upper)

    val p2o = errCounts.getNamedCount("p2o") ?: 0
    val p1o = errCounts.getNamedCount("p1o") ?: 0
    val p1u = errCounts.getNamedCount("p1u") ?: 0
    val p2u = errCounts.getNamedCount("p2u") ?: 0

    val tracker = TrackerImpl()
    val Tneeded = 1.0 / alpha

    var Twor = 1.0
    for (idx in 0..Npop) {
        val n = idx + 1
        tracker.update(noerror)
        val mj = populationMeanIfH0(N = Npop, withoutReplacement = true, tracker)
        val payoff = 1.0 + bet * (noerror - mj)
        Twor *= payoff
        if (Twor >= Tneeded)
            return n
    }
    return 0

}