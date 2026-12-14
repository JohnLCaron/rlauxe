package org.cryptobiotic.rlauxe.co.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.auditcenter.AuditReason
import org.cryptobiotic.rlauxe.auditcenter.ComparisonMvr
import org.cryptobiotic.rlauxe.co.corla.CorlaPrng
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.util.roundToClosest
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.forEach

private val logger = KotlinLogging.logger("MakeStrata")
private val silent = true


//// calculate how many samples each contest has, using Neils algorithm for multicounty samples
// this is used to measure the risk for ColoradoRLA uniform sampling

/*
For each county that the contest is in, calculate the county sample rate as

    countySampleRate = (number of combined samples in the county) / (total ballot cards in the county)

Find the minimum countySampleRate over all counties that the contest is in.
For each county, randomly choose and discard extra samples, until all counties have the same sample rate.
The number of remaining samples for each county = nsamples(county).

The total cards in each county = ncards(county).
The margin in votes of a contest in a county = voteMargin(contest, county)
The set of counties that the contest is in = countySet(contest)

The number of samples for a contest is then

    nsamples(contest) = Sum(nsamples(county)) over counties in countySet(contest)

A contest's diluted margin is:

    dilutedMargin(contest) = (Sum(voteMargin(contest, county)) over counties in countySet(contest)) /
                    (Sum (ncards(county)) over counties in countySet(contest))

The estimated risk from the Kaplan-Markov formula:

    payoff = 1.0 - dilutedMargin(contest)/(2*gamma)
    risk = (1 / payoff) ^ nsamples(contest)
 */

// used in ContestMergedInfo
// Neals algorithm: use the minimum rate across strata
// depends only on the set of counties used by the contest and the Strata for those contests
// use the total samples in the county = stratum.nmvrs, do not distinguish between if they were county or state sampled
fun makeContestStrata(strataName: String, contestCounties: Set<String>, strata: Map<String, Stratum>): Stratum {
    val rates = contestCounties.map {
        val stratum = strata[it]
        if (stratum == null || stratum.nmvrs == 0) 1.0 else {
            stratum.nmvrs / stratum.population.toDouble()
        }
    }
    val minRate = rates.min()

    // reduce the county cvrs to the minimum rate, so there is a uniform rate across the counties
    var npop = 0
    var sumSamplesForCounty = 0
    contestCounties.forEach {
        val stratum = strata[it]
        if (stratum != null && stratum.countyMvrs != 0) {
            npop += stratum.population
            val samplesForCounty = roundToClosest(stratum.population * minRate)
            sumSamplesForCounty += samplesForCounty
        }
    }
    return Stratum(strataName, population=npop, countyMvrs = sumSamplesForCounty, stateMvrs=0)
}


// if a contest is not in the ContestProgress file, its not a target.
// side effect: countyMvrs are amended with the auditReason
fun makeCountyStrata(input: StatewideInput, countyMvrs: Map<String, List<ComparisonMvr>>): List<Stratum> {
    val strata = mutableListOf<Stratum>()
    val countyPopulation: Map<String, Int> = input.countyPopulation()

    // TODO dont know the number of state samples, assume < 300
    val stateSequence = CorlaPrngState(input, statewideNmvrs = 300, false)

    countyMvrs.forEach { (county, mvrs) ->
        // the number of county samples are <= mvrs
        val countySequence = CorlaPrngCounty(input, county, mvrs.size, false)
        mvrs.forEach { mvr ->
            val prnId= "$county: ${mvr.imprintedId()}"
            if (countySequence.claims(prnId)) mvr.auditReason = AuditReason.county_wide_contest
            else if (stateSequence.claims(prnId)) mvr.auditReason = AuditReason.state_wide_contest
            else if (!silent) println("unclaimed ${prnId}")
        }
        val countyCount = mvrs.count { it.auditReason == AuditReason.county_wide_contest }
        val stateCount = mvrs.count { it.auditReason == AuditReason.state_wide_contest }
        strata.add(Stratum(county, population=countyPopulation[county]!!, countyMvrs = countyCount, stateMvrs=stateCount))
    }

    return strata
}

class CorlaPrngState(val stateInput: StatewideInput, val statewideNmvrs: Int, val verbose: Boolean = false) {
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

class CorlaPrngCounty(stateInput: StatewideInput, val county: String, val countyNmvrs: Int, verbose: Boolean = false) {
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