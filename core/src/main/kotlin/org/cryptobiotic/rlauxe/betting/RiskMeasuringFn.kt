package org.cryptobiotic.rlauxe.betting

/**
 * Interface for defining a betting function.
 *
 * Choose the amount to bet (aka lambda) for a given sample number and associated sample value.
 * "λi can be a predictable function of the data X1 , . . . , Xi−1" COBRA section 4.2
 *  The bet must only use the previous samples.
 */
interface BettingFn {
    fun bet(prevSamples: Tracker, show: Boolean = false): Double
}

/** All risk measuring functions implement this */
interface RiskMeasuringFn {
    fun testH0(
        maxSamples: Int,
        terminateOnNullReject: Boolean,
        startingTestStatistic: Double = 1.0, // T, must grow to 1/riskLimit for success
        drawSample: () -> Double,
    ): TestH0Result
}

// NOTE: contest status is min rank over assertion's status
enum class TestH0Status(val rank: Int, val complete: Boolean, val success: Boolean) {
    // starting state
    InProgress(0,false, false),

    //// possible returns from RiskTestingFn
    LimitReached(1,false, false),  // cant tell from the number of samples available
    StatRejectNull(2,true, true), // statistical rejection of H0
    // only happens when sampling without replacement all the way close to Nc
    SampleSumRejectNull(3,true, true), // SampleSum > Nc / 2, so we know H0 is false
    AcceptNull(4,true, false), // SampleSum + (all remaining ballots == 1) < Nc / 2, so we know that H0 is true.

    // set manually by auditor
    AuditorRemoved(9, true, false),  // auditor decided to remove it

    // preAuditStatus contest status set by ContestWithAssertions
    NoLosers(11,true, true),  // no losers, ie ncandidates <= nwinners
    NoWinners(12,true, true),  // no winners, eg all candidates have < minFraction

    // preAuditStatus contest status set by checkContestsCorrectlyFormed and VerifyContests
    ContestMisformed(13,true, false), // Contest incorrectly formed
    MinMargin(14,true, false), // margin too small for RLA to efficiently work
    MinSize(15,true, false), // population is too small for RLA to efficiently work
    TooManyPhantoms(5,true, false), // too many phantoms, makes margin < 0

    // set by sampleWithContestCutoff
    FailMaxSamplesAllowed(16,true, false),  // estimated samples greater than maximum samples allowed
    FailMaxRoundsAllowed(17,true, false),  // estimated samples greater than maximum samples allowed
    FailMaxSamplePct(18,true, false),      // estimated samples greater than maximum samples allowed
}

// LOOK pvalueLast = pvalueMin when you terminate on p < risk.
//   but not when you hit maxSamples
//   but not "risk measuring" audits.
data class TestH0Result(
    val status: TestH0Status,  // how did the test conclude?
    val sampleCount: Int,      // number of samples used in testH0
    val pvalueMin: Double,     // smallest pvalue in the sequence.
    val pvalueLast: Double,    // last pvalue.
    val firstBet: Double? = null,
    val sequences: DebuggingSequences? = null,
) {
    override fun toString() = buildString {
        append("TestH0Result status=$status")
        append(" sampleCount=$sampleCount")
        append(" pvalueMin=${pvalueMin}")
        append(" pvalueLast=${pvalueLast}")
    }
}

// a way to pull out debugging information from the RiskMeasuringFn
class DebuggingSequences {
    var isOn = false
    val xs = mutableListOf<Double>()
    val bets = mutableListOf<Double>()
    val mjs = mutableListOf<Double>()
    val tjs = mutableListOf<Double>()
    val testStatistics = mutableListOf<Double>()

    fun add(x: Double, bet: Double, mj: Double, tj: Double, testStatistic: Double) {
        this.xs.add(x)
        this.bets.add(bet)
        this.mjs.add(mj)
        this.tjs.add(tj)
        this.testStatistics.add(testStatistic)
    }

    // That is, min(1, 1/Tj ) is an “anytime P -value” for the composite null hypothesis θ ≤ µ. ALPHA (9)
    // Technically should be min (1, 1 / testStatistic), but we want to use it just to capture 1 / Tj, in order to start
    // muliple round estimation from where it left off. If you start the estimatiom from the beginning, it will probably just
    // deliver the same estimate; that is, it wont tell you how many _more_ samples are needed.
    fun pvalues(): List<Double> {
        return testStatistics.map { 1.0 / it }
    }
}