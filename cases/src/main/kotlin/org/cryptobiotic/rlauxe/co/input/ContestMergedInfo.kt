package org.cryptobiotic.rlauxe.co.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.auditcenter.AuditReason
import org.cryptobiotic.rlauxe.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.auditcenter.ComparisonMvr
import org.cryptobiotic.rlauxe.auditcenter.getAuditReason
import org.cryptobiotic.rlauxe.betting.estSampleSizeStandardBet
import org.cryptobiotic.rlauxe.co.auditcenter.ContestProgress
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.util.noerror
import kotlin.collections.forEach
import kotlin.collections.set

private val logger = KotlinLogging.logger("ContestMergedInfo")

// Make MergedContestInfo, countyStrata.
// create merged contest from the canonical contests, merge in the round info
// use only canonical names
// add strata info for multi-county contests
data class ContestMergedInfo(
    // canonical
    val canonicalContest: CanonicalContest,
    val contestName: String,
    val choices: List<String>, // canonical choice names
    val counties: Set<String>,
    val voteForN: Int,  // winners_allowed
    val marginInVotes: Int, // min_margin
    val riskLimit: Double, // risk_limit

    /// CORLA
    val corlaReason: AuditReason,
    val corlaPop:Int,        // ballot_card_count = corla population
    val corlaNc:Int,         // contest_ballot_card_count
    val corlaEstSamples: Int,  // uses margin = marginInVotes / corlaPop

    // rlauxe style based
    val rlauxeEstSamples: Int,  // uses margin = marginInVotes / corlaNc
) {
    var strata: Stratum? = null
    var errors = emptyList<Int>()

    fun addStrata(statewideMvrCount: Map<String, Int>, countyStrata: Map<String, Stratum>) {
        strata = when {
            (counties.size == 1) -> {
                val test = countyStrata[counties.first()]
                if (test == null) {
                    logger.warn{"no strata for counties ${counties} contest ${contestName}"}
                }
                test!!
            }
            // fun computeStrataMinRate(strataName: String, contestCounties: Set<String>, statewideMvrCount: Map<String, Int>, strataMap: Map<String, Stratum>): Stratum {
            else -> computeStrataMinRate(contestName, counties, statewideMvrCount, countyStrata)
        }
    }

    fun addErrors(cmc: ContestMvrErrors?) {
        if (cmc == null) return
        errors = listOf(cmc.p2o, cmc.p1o, cmc.p1u, cmc.p2u)
    }
}

// data class MergedInfo(
    // val mergedContestInfo: List<ContestMergedInfo>,
    // val countyStrata: Map<String, Stratum>,
    // val statewideContests: List<ContestRound>, // from contest round, not mvrs TODO NOT USED
// )

fun makeMergedInfo(input: StatewideInput): List<ContestMergedInfo> {
    val canonical: Map<String, CanonicalContest> = input.canonicalContests() // has the canonical name

    // data class ContestRound(
    //    val contest_name: String,
    //    val audit_reason: String,
    //    val random_audit_status: String,
    //    val winners_allowed: Int,
    //    val ballot_card_count: Int,         // population size = eg county size when uniform audit
    //    val contest_ballot_card_count: Int,  // Nc = number of cards with this contest on it
    //    val winners: String,
    //    val min_margin: Int,
    //    val risk_limit: Double,  // TODO use this?
    //    val audited_sample_count: Int,
    //    val two_vote_over_count: Int,
    //    val one_vote_over_count: Int,
    //    val one_vote_under_count: Int,
    //    val two_vote_under_count: Int,
    //    val disagreement_count: Int,
    //    val gamma: Double,      // and this ?? = 1.03905000
    //    val overstatements: Int,
    //    val optimistic_samples_to_audit: Int, // check if these ever differ
    //    val estimated_samples_to_audit: Int,
    //)
    val contestRounds: List<ContestProgress> = ContestProgress.readFromFile(input.contestProgressFile(), input) // one line for each contest
    val contestRoundsMap = mutableMapOf<String, ContestProgress>()
    contestRounds.forEach {
        val ccname = input.convertContestName("contestRound", it.contest_name)
        if (ccname != null) contestRoundsMap[ccname] = it
    }

    /* is there some other way to find single counties besides targetContestsFile, which has nonstandard names ...
    val targetContests: List<TargetContest> = if (input.targetContestsFile == null) emptyList() else
        TargetContest.readFromFile(input.targetContestsFile!!)
    val singleContests = targetContests.filter { it.remarks.startsWith("Single") }.map { "${it.countyName} - ${it.contestName}" }.toSet() */

    // mergedContestInfo in canonical list order, which seems to be alphabetic; this determines contest id ordering.
    val mergedContestInfos = mutableListOf<ContestMergedInfo>()
    canonical.values.forEach { cc: CanonicalContest ->
        val round = contestRoundsMap[cc.contestName]

        if (round == null) {
            logger.warn { "No contestRound for ${cc}"}

            mergedContestInfos.add(
                ContestMergedInfo(
                    cc,
                    cc.contestName,
                    cc.choices,
                    cc.counties,
                    voteForN = 1,
                    marginInVotes = 0,
                    riskLimit = .04, // TODO

                    corlaReason = AuditReason.none,
                    corlaPop = 0,
                    corlaNc = 0,
                    corlaEstSamples = 0,
                    rlauxeEstSamples = 0,
                )
            )

        } else {

            val npop = round.contest_ballot_card_count
            val rlauxeMargin = round.min_margin / npop.toDouble() // min_margin is from the min assertion
            val noerror = noerror(rlauxeMargin, 1.0) // only works for Plurality
            val rlauxeEstSamples = estSampleSizeStandardBet(npop, noerror, round.risk_limit)

            mergedContestInfos.add(
                ContestMergedInfo(
                    cc,
                    cc.contestName,
                    cc.choices,
                    cc.counties,
                    round.winners_allowed,
                    round.min_margin,
                    round.risk_limit,

                    corlaReason = getAuditReason(round.audit_reason),
                    corlaPop = round.ballot_card_count,
                    corlaNc = round.contest_ballot_card_count,
                    corlaEstSamples = round.optimistic_samples_to_audit,

                    rlauxeEstSamples = rlauxeEstSamples,
                )
            )
        }
    }

    // all we want from contestMvrComparison is the error counts; TODO simplify
    val contestMvrComparison: Map<String, ContestMvrErrors> = MvrComparisons(input, minfos = mergedContestInfos.associateBy{ it.contestName }, keepLines = false).mcontests
    val strata = input.countyStrataMap
    val statewideMvrCount: Map<String, Int> = strata.mapValues { it.value.stateMvrs }
    mergedContestInfos.forEach { mcontest ->
        mcontest.addStrata(statewideMvrCount, strata)
        mcontest.addErrors(contestMvrComparison[mcontest.contestName])
    }
    return mergedContestInfos
}

/*
fun makeCountyStrata(input: StatewideInput): List<Stratum> {
    val statewideContests = mutableMapOf<String, Boolean>()

    // could use the contest progress' "state_wide_contest" and "county_wide_contest" as proxies for "state sampled" and "county sampled"
    val progress: Map<String, ContestProgress> = input.roundContests() // contestName -> ContestProgress
    progress.forEach { (contestName, contestp) ->
        statewideContests[contestName] = contestp.statewide()
    }

    val countySamples = mutableMapOf<String, Int>() // countyName -> countyCount
    val stateSamples = mutableMapOf<String, Int>() // countyName -> stateCount

    // then count mvrs in the mvr file, matching contest names NOT;
    // probably have to use the cvr id. could generate list of state samples ....
    val mvrs: List<ComparisonMvr> = input.cardComparison().mvrs
    mvrs.forEach { mvr ->
        val county = mvr.county()
        val statewide =
        if (mvr.statewide()) { // match the contest name
            val accum = stateSamples.getOrDefault(county, 0)
            stateSamples[mvr.county()] = accum + 1
        } else {
            val accum = countySamples.getOrDefault(county, 0)
            countySamples[mvr.county()] = accum + 1
        }
    }

    val strata = mutableListOf<Stratum>()
    input.counties().forEach { countyName ->
        val countyInput = input.corlaCountyInput(countyName)
        if (countyInput == null) logger.warn{"No countyInput for $countyName"} else {
            val countyCount = countySamples[countyName] ?: 0
            val stateCount = stateSamples[countyName] ?: 0
            strata.add(Stratum(countyName, nmvrs = stateCount + countyCount, countyInput.countyPopulation(), countyMvrs = countyCount))
        }
    }
    return strata
} */