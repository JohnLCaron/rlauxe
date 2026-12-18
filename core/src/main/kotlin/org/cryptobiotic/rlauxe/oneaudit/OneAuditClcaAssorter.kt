package org.cryptobiotic.rlauxe.oneaudit

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.CvrIF
import org.cryptobiotic.rlauxe.betting.ClcaErrorRates
import org.cryptobiotic.rlauxe.betting.ClcaErrorTracker
import org.cryptobiotic.rlauxe.betting.GeneralAdaptiveBetting
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.util.roundUp
import kotlin.collections.component1
import kotlin.collections.component2

import kotlin.math.ln

/** See OneAudit Section 2.3.
 * Suppose we have a CVR ci for every ballot card whose index i is in C. The cardinality of C is |C|.
 * Ballot cards not in C are partitioned into G ≥ 1 disjoint groups {Gg} for which reported assorter subtotals are available.
 * Let
 *    Āc = AVG_N(A(ci)), Āc_C = AVG_C(A(ci)), Āc_Gg = AVG_Gg(A(ci))
 *    Āb = AVG_N(A(bi)), Āb_C = AVG_C(A(bi)), Āb_Gg = AVG_Gg(A(bi))
 * The assertion is the claim Āb > 1/2.
 * The reported assorter mean Āc > 1/2.
 *
 * We dont actually have ci for i in Gg, so we declare A(ci) := Âc_Gg, the average value in group Gg.
 * From eq 7 define B(bi, ci) ≡ (1 − (ωi / u)) / (2 − v/u) = (u - A(ci) + A(bi)) / (2u - v) in [0, 2u/(2u-v)]] (OA 6)
 *   B̄b = AVG_N((u - A(ci) + A(bi)) / (2u - v) =  u - AVG_N(A(ci)) + AVG_N(A(bi)) / (2u - v) =
 *        (u - Āc + Āb)  / (2u - v)
 *  define v := 2Āc − 1 ≤ 2u − 1 < 2u     [show that (2u - 2Āc + 1) > 0, so dont flip the sign]
 *   Bb = (u - Āc + Āb)  / (2u - 2Āc + 1)       (OA 7)
 * So B̄b > 1/2  iff  (u - Āc + Āb) / (2u - 2Āc + 1) > 1/2  iff  (u - Āc + Āb) > (u - Āc + 1/2) iff  Āb > 1/2   (OA 8)
 * If the reported tallies are correct, i.e., if Āc = Āb = (v + 1)/2, then
 *  B̄b = u /(2u − v)       (OA 9)
 */

/* TODO OneAudit p.9-12 affine transform
This algorithm be made more efficient statistically and logistically in a variety
of ways, for instance, by making an affine translation of the data so that the
minimum possible value is 0 (by subtracting the minimum of the possible over-
statement assorters across batches and re-scaling so that the null mean is still
1/2) and by starting with a sample size that is expected to be large enough to
confirm the contest outcome if the reported results are correct.

"Your intuition is right: if you don't use the same affine transformation for the entire pool of cards, you'd have to
introduce weights and/or use stratified sampling to make the null mean for the whole contest 1/2. But a single affine
transformation could be based on the minimum possible value across all batches and the resulting implicit scaling
needed to get back to 1/2. So it could be used, but might not help much if the ONEAudit cvrs are for batches
(rather than for the whole election) and the batches are heterogeneous.

Ive been thinking only about "hybrid" audits, where you have one "batch" that has Cvrs, and one or more pools where you only have the batch totals,
as in the San Francisco example for OneAudit in SHANGRLA.
In that case,  the CVR batch values are in the range [0, 2 * noerror], and the "minimum possible value across all batches" is 0, so there's nothing to be gained.

But, eq (10) would be useful in the case where all the batches are pooled data, and the minimum possible value across
all batches is non-zero. This use case I havent started to work with, but it sounds like I should, since
OneAudit will be "far more efficient than BLCA"." 4/27/25 email

Moving from tests about raw assorter values to tests about overstatements rel-
ative to ONE CVRs derived from overall contest totals is just an affine trans-
formation: no information is gained or lost. Thus, if we audited using an affine
equivariant statistical test, the sample size should be the same whether the data
are the original assorter values (i.e., BPA) or overstatements from ONE CVRs.
However, the statistical tests used in RLAs are not affine equivariant because
they rely on a priori bounds on the assorter values. The original assorter values
will generally be closer to the endpoints of [0, u] than the transformed values
are to the endpoints of [0, 2u/(2u − v)].

To see why, suppose that there are
no reported CVRs (C = ∅) and that only contest totals are reported from the
system—so every cast ballot card is in G1 . For a BPA, the population values
from which the sample is drawn are the original assorter values {A(bi )}, which
for many social choice functions can take only the values 0, 1/2, and u. For
instance, consider a two-candidate plurality contest, Alice v. Bob, where Alice
is the reported winner. This can be audited using a single assorter that assigns
the value 0 to a card with a vote for Bob, the value u = 1 to a card with a vote
for Alice, and the value 1/2 to other cards. In contrast, for a comparison audit,
the possible population values {B(bi )} are

...

Unless v = 1—i.e., unless every card was reported to have a vote for Alice—
the minimum value of the overstatement assorter is greater than 0 and the
maximum is less than u.

A test that uses the prior information xj ∈ [0, u] may not be as efficient for
populations for which xj ∈ [a, b] with a > 0 and b < u as it is for populations
where the values 0 and u actually occur. An affine transformation of the over-
statement assorter values can move them back to the endpoints of the support
constraint by subtracting the minimum possible value then re-scaling so that the
null mean is 1/2 once again, which reproduces the original assorter, A:
 */

// for a specific assorter, all the averages in each pool
data class AssortAvgsInPools (
    val assortAverage: Map<Pair<String, Int>, Double>, // poolId -> average assort value
)

class OneAuditClcaAssorter(
    info: ContestInfo,
    assorter: AssorterIF,   // A(mvr) Use this assorter for the CVRs
    val poolAverages: AssortAvgsInPools,
) : ClcaAssorter(info, assorter) {

    override fun classname() = this::class.simpleName

    // convenient place to put this; set from outside.
    // TODO may be very large, may not want to serialize to Json, perhaps rehydrate from cardPool.csv ?
    var oaAssortRates = OneAuditAssortValueRates(emptyMap(), 0)

    fun poolAverage(poolId: Pair<String, Int>) = poolAverages.assortAverage[poolId]

    // B(bi, ci)
    override fun bassort(mvr: CvrIF, cvr: CvrIF): Double {

        if (cvr.poolId() == null) { // poolId discriminates OneAudit pools vs cvrs
            return super.bassort(mvr, cvr)
        }

        // TODO add verifier of poolAvg existence
        val poolAverage = poolAverage(cvr.poolId()!!)
        if (poolAverage == null) {
            logger.error{"OneAuditClcaAssorter couldnt find pool Avg for pool ${cvr.poolId()}"}
            return 0.0
        }

        val overstatement = overstatementPoolError(mvr, poolAverage, cvr.hasStyle()) // ωi
        val tau = (1.0 - overstatement / this.assorter.upperBound()) // τi eq (6)

        val result =  tau * noerror()  // Bi eq (7)
        if (result > upperBound()) {
            throw RuntimeException("OneAuditClcaAssorter result $result > upper ${upperBound()}")
        }

        // eq 10 of OneAudit.
        return result
    }

    fun overstatementPoolError(mvr: CvrIF, poolAvgAssortValue: Double, hasStyle: Boolean): Double {
        val mvr_assort =
            if (mvr.phantom()) 0.0
            else if (!mvr.hasContest(info.id)) {
                if (hasStyle) 0.0 else 0.5
            }
            else this.assorter.assort(mvr, usePhantoms = false)

        // val cvr_assort = if (cvr.phantom) .5 else poolAvgAssortValue TODO see Issue#4
        val cvr_assort = poolAvgAssortValue
        return cvr_assort - mvr_assort
    }

    // TODO modify this for WOR
    // expected sample size if there are no clca errors
    override fun sampleSizeNoErrors(Npop: Int, bet: Double, alpha: Double): Int {
        var p0 = 1.0 - oaAssortRates.sumRates
        if (p0 < 0.0) p0 = 0.0
        val noerrorTerm = ln(1.0 + bet * (noerror - 0.5)) * p0

        var sumOneAuditTerm = 0.0
        oaAssortRates.rates.forEach { (assortValue: Double, rate: Double) ->
            sumOneAuditTerm += ln(1.0 + bet * (assortValue - 0.5)) * rate
        }
        val lnPayoff = noerrorTerm + sumOneAuditTerm

        // N = ln(1/alpha) / (ln(1 + λc (noerror − .5))*p0 + Sum( ln(1 + λc (a_pk − .5)*p_pk))
        val N =  roundUp((-ln(alpha) / lnPayoff))
        return N
    }

    // TODO modify this for WOR
    // expected sample size if there are clca errors
    // for clcaErrorCounts with phantoms added, use AssertionRound.calcNewMvrsNeeded()
    override fun sampleSizeWithErrors(Npop: Int, bet: Double, alpha: Double, clcaErrorRates: ClcaErrorRates): Int {
        var p0 = 1.0 - clcaErrorRates.sumRates()
        if (p0 < 0.0) p0 = 0.0
        val noerrorTerm = ln(1.0 + bet * (noerror - 0.5)) * p0

        var sumErrors = 0.0
        clcaErrorRates.errorRates.forEach { (assortValue: Double, rate: Double) ->
            sumErrors += ln(1.0 + bet * (assortValue - 0.5)) * rate
        }

        var sumOneAuditTerm = 0.0
        oaAssortRates.rates.forEach { (assortValue: Double, rate: Double) ->
            sumOneAuditTerm += ln(1.0 + bet * (assortValue - 0.5)) * rate
        }

        val lnPayoff = noerrorTerm + sumErrors + sumOneAuditTerm

        // N = ln(1/alpha) / (ln(1 + λc (noerror − .5))*p0 + Sum( ln(1 + λc (a_pk − .5)*p_pk))
        val N =  roundUp((-ln(alpha) / lnPayoff))
        return N
    }

    fun estWithOptimalBet2(contest: ContestWithAssertions, maxLoss: Double, alpha: Double, clcaErrorRates: ClcaErrorRates?): Pair<Int, Double> {
        val upper = assorter.upperBound()
        val betFn = GeneralAdaptiveBetting(
            contest.Npop,
            clcaErrorRates ?: ClcaErrorRates.empty(noerror, upper), // else no errors
            contest.Nphantoms,
            maxLoss = maxLoss,
            oaAssortRates = oaAssortRates,
        )
        val optimalBet = betFn.bet(ClcaErrorTracker(noerror(), upper))

        val estSampleSize = if (clcaErrorRates == null) sampleSizeNoErrors(contest.Npop, optimalBet, alpha) else
            sampleSizeWithErrors(contest.Npop, optimalBet, alpha, clcaErrorRates)

        return Pair(estSampleSize, optimalBet)
    }

    // for Viewer: loser, other, winner
    fun assortValuesForPool(poolId: Pair<String, Int>): String {
        val poolAvg = poolAverages.assortAverage[poolId]
        if (poolAvg == null) return "pool $poolId not found"

        // bassort = [1-poolAvg/u, 1 - (poolAvg -.5)/u, 1 - (poolAvg - u)/u] * noerror
        val u = assorter.upperBound()
        val values = listOf(
            (1.0-poolAvg/u) * noerror,
            (1.0-(poolAvg-.5)/u) * noerror,
            (1.0-(poolAvg-u)/u) * noerror,
        )
        return "pool $poolId poolAvg=$poolAvg values=$values (loser, other, winner)"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OneAuditClcaAssorter) return false
        if (!super.equals(other)) return false

        if (poolAverages != other.poolAverages) return false

        return true
    }

    override fun hashCode(): Int {
        var result = super.hashCode()
        result = 31 * result + poolAverages.hashCode()
        return result
    }

    companion object {
        private val logger = KotlinLogging.logger("OneAuditClcaAssorter")
    }
}