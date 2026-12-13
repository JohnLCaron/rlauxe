package org.cryptobiotic.rlauxe.co.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.auditcenter.AuditReason
import org.cryptobiotic.rlauxe.auditcenter.ComparisonMvr
import org.cryptobiotic.rlauxe.co.corla.CorlaPrng
import org.cryptobiotic.rlauxe.corlaCounty.CountyManifest
import org.cryptobiotic.rlauxe.corlaCounty.StateManifest
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.util.roundToClosest
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.forEach

private val logger = KotlinLogging.logger("Stratum")
private val silent = true

// TODO compare wuith Stratum.computeMulticountyStrata()
// used in ContestMergedInfo
// Neals algorithm: use the minimum rate across strata
// depends only on the set of counties used by the contest and the Strata for those contests
fun computeStrataMinRate(strataName: String, contestCounties: Set<String>, statewideMvrCount: Map<String, Int>, strataMap: Map<String, Stratum>): Stratum {
    var npop = 0
    var countyMvrCount = 0
    var stateMvrCount = 0 // sum of mvrs in the counties that the contest is in
    val rates = contestCounties.map {
        stateMvrCount += statewideMvrCount[it] ?: 0
        val strata = strataMap[it]

        if (strata == null || strata.nmvrs == 0) 1.0 else {
            npop += strata.population
            countyMvrCount += strata.countyMvrs                              // includes both state and county samples that are in this county
            strata.countyMvrs / strata.population.toDouble()        // but it does seem that the state samples should be added without scaling by min rate, at least for targeted contest ??
        }
    }
    val minRate = rates.min()

    // reduuce the county cvrs to the minimum rate, so there is a uniform rate across the counties
    var nmvrs = 0
    contestCounties.forEach {
        val strata = strataMap[it]
        if (strata != null && strata.countyMvrs != 0) {
            val truncSamples = roundToClosest(strata.population * minRate)
            nmvrs += truncSamples
        }
    }
    return Stratum(strataName, nmvrs=nmvrs, npop, countyMvrs = (nmvrs - stateMvrCount))
}

// if a contest is not in the ContestProgress file, its not a target.
// side effect: countyMvrs are amended with the auditReason
fun makeCountyStrata(input: StatewideInput, countyMvrs: Map<String, List<ComparisonMvr>>): List<Stratum> {
    /*
    val statewideContests = mutableListOf<ContestProgress>()
    val countyContests = mutableListOf<ContestProgress>()

    // find contest progress' "state_wide_contest" and "county_wide_contest" as proxies for "state sampled" and "county sampled"
    val progress: Map<String, ContestProgress> = input.roundContests() // contestName -> ContestProgress
    progress.values.forEach { contestp ->
        if (getAuditReason(contestp.audit_reason) == AuditReason.state_wide_contest) statewideContests.add(contestp)
        if (getAuditReason(contestp.audit_reason) == AuditReason.county_wide_contest) countyContests.add(contestp)
        if (getAuditReason(contestp.audit_reason) == AuditReason.single_county) countyContests.add(contestp) // pretend
    } */

    val strata = mutableListOf<Stratum>()

    val countyPopulation: Map<String, Int> = input.countyPopulation()

    // data class CardComparisonResults(
    //    val countyMvrs: Map<String, List<ComparisonMvr>>,
    //    val mvrs: List<ComparisonMvr>, // lines are aggregated by dbid.
    //    val stylesByCounty: List<CountyStylesFromMvrs>
    //)
    // val mvrResults = input.cardComparison()

    // TODO dont know the number of samples needed yet
    val stateSequence = CorlaPrngState2(input, statewideNmvrs = 300, false)

    countyMvrs.forEach { (county, mvrs) ->
        // the number of county samples are <= mvrs
        val countySequence = CorlaPrngCounty2(input, county, mvrs.size, false)
        mvrs.forEach { mvr ->
            val prnId= "$county: ${mvr.imprintedId()}"
            if (countySequence.claims(prnId)) mvr.auditReason = AuditReason.county_wide_contest
            else if (stateSequence.claims(prnId)) mvr.auditReason = AuditReason.state_wide_contest
            else if (!silent) println("unclaimed ${prnId}")
        }
        val countyCount = mvrs.count { it.auditReason == AuditReason.county_wide_contest }
        val stateCount = mvrs.count { it.auditReason == AuditReason.state_wide_contest }
        strata.add(Stratum(county, nmvrs = stateCount + countyCount, countyPopulation[county]!!, countyMvrs = countyCount))
    }

    return strata
}


class CorlaPrngState2(val stateInput: StatewideInput, val statewideNmvrs: Int, val verbose: Boolean = false) {
    val prnIdSequence: List<Pair<Int, String>>  // prn, Id
    val idSet: Set<String> // unique Ids, remove duplicates

    init {
        val manifest = stateInput.statewideManifest()
        // println("  manifest.totalCards=${manifest.totalCards}")

        val prng = CorlaPrng(stateInput.seed, true, 1, manifest.totalCards) // without replacement (!)

        val prns = mutableListOf<Int>()
        repeat(statewideNmvrs) { prns.add(prng.next()) }
        if (verbose) println("  prns size=${prns.size} unique=${prns.toSet().size}")


        // require(population == manifest.totalCards)

        prnIdSequence = prns.map { prn -> Pair(prn, manifest.idFromIndex(prn)) }
        idSet = prnIdSequence.map{ it.second }.toSet()
        if (verbose) println("  prnIdSequence size=${prnIdSequence.size} unique=${idSet.size}")
    }

    fun claims(id: String): Boolean {
        return idSet.contains(id)
    }
}

class CorlaPrngCounty2(stateInput: StatewideInput, val county: String, val countyNmvrs: Int, verbose: Boolean = false) {
    val prnIdSequence: List<String>
    val prnIdSet: Set<String>

    init {
        if (!silent)  println("-------------- $county")
        val countyManifest = stateInput.countyManifest(county)!!
        // require(population == countyManifest.nballotCards)

        // modulus max - min + 1 = 1_444_047
        val prng = CorlaPrng(stateInput.seed, true, 1, countyManifest.nballotCards) // without replacement (!)
        if (verbose) println("  county population=${countyManifest.nballotCards} nmvrs =${countyNmvrs}") // 2020 doesnt know which are statewide

        val prns = mutableListOf<Int>()
        repeat(countyNmvrs) { prns.add(prng.next()) }
        if (verbose) println("  prns size=${prns.size} unique=${prns.toSet().size}")

        prnIdSequence = prns.map { prn -> countyManifest.idFromIndex(prn, 0) }
        prnIdSet = prnIdSequence.toSet()
        if (verbose) println("  sequence size=${prnIdSequence.size} unique=${prnIdSet.size}")
    }

    fun claims(id: String): Boolean {
        return prnIdSet.contains(id)
    }
}