package org.cryptobiotic.rlauxe.strata

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.ContestRound
import org.cryptobiotic.rlauxe.betting.estSampleSizeStandardBet
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.roundToClosest
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import kotlin.collections.set
import kotlin.math.max
import kotlin.text.drop
import kotlin.text.split

private val logger = KotlinLogging.logger("Stratum")

// for one county or a multicounty. TODO rename to stratum
data class Stratum(
    val strataName: String, // county or canonical contest name
    val nmvrs: Int, // the total number of mvrs drawn in this county
    val population: Int,  // round.ballot_card_count == population
    val countyMvrs: Int, // the number of mvrs drawn in this county that are from the county sampling
) {
    val stateMvrs = nmvrs - countyMvrs // the number of mvrs drawn in this county that are from the state sampling
    override fun toString(): String {
        return "$strataName: population=$population, countyMvrs=$countyMvrs, stateMvrs=$stateMvrs, nmvrs=$nmvrs, )"
    }
}

//// calculate how many samples each contest has, using Neils algorithm for multicounty samples
// this is used to measure the risk for ColoradoRLA uniform sampling
// countyStratum input holds the single contest counties haveMvrs
// val useAll = auditRound.auditorMaxNewMvrs != null
fun setHaveSampleSize(contestsIncluded: List<ContestRound>, countyStratum: Map<String, Stratum>, useAll: Boolean): Map<String, Int> {
    if (useAll) {
        contestsIncluded.forEach { contestRound: ContestRound ->
            val counties = counties(contestRound.contestUA)
            if (counties != null) {
                var sumAcrossCounties = 0
                counties.forEach {
                    sumAcrossCounties += countyStratum[it]?.nmvrs ?: 0
                }
                contestRound.haveSampleSize = sumAcrossCounties
            }
        }
        return countyStratum.mapValues { it.value.nmvrs }
    }
    /* first make the county strata
        val contestMap = contestsIncluded.associateBy { it.name }
    val strataMap = mutableMapOf<String, Stratum>()
    haveFromPools.mapValues { (countyName, haveMvrs) ->
        val contest = contestMap[countyName] ?: return@mapValues
        Stratum(countyName, haveMvrs, contestMap[it.key])
    } */

    val wantFromPools = mutableMapOf<String, Int>()
    contestsIncluded.forEach { contestRound: ContestRound ->
        val counties = counties(contestRound.contestUA)
        if (counties != null) {
            if (counties.size == 1) {
                contestRound.haveSampleSize = countyStratum[counties.first()]!!.nmvrs
            } else {
                val strata = computeMulticountyStrata(contestRound.name, counties.toSet(), countyStratum)
                contestRound.haveSampleSize = strata.nmvrs
            }
        }
    }
    return wantFromPools
}

// Neals algorithm: use the minimum rate across strata
private fun computeMulticountyStrata(name: String, counties: Set<String>, countyStratum: Map<String, Stratum>): Stratum {
    var orgSamples = 0
    val minRate = counties.map {
        val s = countyStratum[it]
        if (s == null) 1.0 else {
            orgSamples += s.nmvrs
            s.nmvrs / s.population.toDouble()
        }
    }.min()

    var npop = 0
    var nmvrs = 0
    counties.forEach {
        val strata = countyStratum[it]
        if (strata != null) {
            npop += strata.population
            val truncSamples = roundToClosest(strata.population * minRate)
            nmvrs += truncSamples
        }
    }
    return Stratum(name, nmvrs=nmvrs, population=npop, countyMvrs=0)
}

// get list of counties that this contest has
private fun counties(contestUA: ContestWithAssertions): List<String>? {
    var counties = contestUA.contest.info().metadata.get("CORLAcounties")
    if (counties == null) contestUA.contest.info().metadata.get("Counties")
    if (counties == null) return null
    if (counties.startsWith("["))
        counties = counties.drop(1).dropLast(1) // [county1, county2]
    return counties.split(",".toRegex()).dropLastWhile { it.isEmpty() }
}

////////////////////////////
// used in viewer resample()

// return county -> Stratum
fun calcCountyStrataWant(contestsIncluded: List<ContestRound>, alpha: Double): List<Stratum> {
    val maxWanted = calcMaxWantedForSingleCountyContests(contestsIncluded, alpha)

    val countyStrata = mutableListOf<Stratum>()
    contestsIncluded.forEach { contestRound: ContestRound ->
        val counties = counties(contestRound.contestUA)
        if (counties != null && counties.size == 1) {
            val county = counties.first()
            val wantFromPool = maxWanted[county]!!
            countyStrata.add(Stratum( county, nmvrs=wantFromPool, population=contestRound.contestUA.Npop, countyMvrs=0))
        }
    }
    return countyStrata
}

// return county -> maxSamplesWanted
private fun calcMaxWantedForSingleCountyContests(contestsIncluded: List<ContestRound>, alpha: Double): Map<String, Int> {
    val maxWantedInCounty = mutableMapOf<String, Int>()
    contestsIncluded.forEach { contestRound: ContestRound ->
        val counties = counties(contestRound.contestUA)
        if (counties != null && counties.size == 1) {
            val county = counties.first()
            val maxWanted = maxWantedInCounty.getOrDefault(county, 0)
            val risk = contestRound.auditorWantRisk ?: alpha
            maxWantedInCounty[county] = max(maxWanted, calcEstMvrs(contestRound.contestUA, risk))
        }
    }
    return maxWantedInCounty
}

// calculate a contests estimated Mvrs, given alpha, npop, and noerror
private fun calcEstMvrs(contestUA: ContestWithAssertions, alpha: Double): Int {
    val minAssertion = contestUA.minClcaAssertion()
    if (minAssertion == null) return 0
    val noerror = minAssertion.noerror // TODO can we use this ??
    return estSampleSizeStandardBet(contestUA.Npop, noerror, alpha)
}

/////////////////////////////////////////////////////////////////////////////////////

fun writeStrataData(topdir: String, strata: List<Stratum>) {
    // misc data by county / strata
    val outputFilename = "$topdir/${CountyAuditRecord.countyDataFile}"
    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    writer.write("county,   nmvrs, ballotCardCount\n")
    strata.sortedBy { it.strataName }.forEach {
        writer.write("${it.strataName}, ${nfn(it.nmvrs, 5)}, ${nfn(it.population, 5)}, ${nfn(it.countyMvrs, 5)}\n")
    }
    writer.close()
    logger.info{"wrote ${strata.size} countyData to $outputFilename"}
}

fun readStrataData(topdir: String): List<Stratum> {
    val inputFilename = "$topdir/${CountyAuditRecord.countyDataFile}"
    val reader: BufferedReader = File(inputFilename).bufferedReader()
    reader.readLine() // skip header line

    val stratumData = mutableListOf<Stratum>()
    while (true) {
        val line = reader.readLine()
        if (line == null) break

        val tokens = line.split(",")
        val countyName = tokens[0]
        val nmvrs = tokens[1].trim().toInt()
        val npop = tokens[2].trim().toInt()
        val countyMvrs = tokens[3].trim().toInt()
        stratumData.add( Stratum(countyName, nmvrs=nmvrs, population=npop, countyMvrs=countyMvrs))
    }
    reader.close()

    return stratumData
}