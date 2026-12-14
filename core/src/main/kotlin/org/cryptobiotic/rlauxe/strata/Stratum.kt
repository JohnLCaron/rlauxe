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
    val population: Int,  // round.ballot_card_count == population
    val countyMvrs: Int, // the number of mvrs drawn in this county that are from the county sampling
    val stateMvrs: Int, // the number of mvrs drawn in this county that are from the state sampling
) {
    val nmvrs = stateMvrs + countyMvrs // the total number of mvrs drawn in this county

    init {
        require(countyMvrs <= population)
        require(stateMvrs <= population)
    }

    override fun toString(): String {
        return "$strataName: population=$population, countyMvrs=$countyMvrs, stateMvrs=$stateMvrs, nmvrs=$nmvrs, )"
    }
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
            countyStrata.add(Stratum( county, population=contestRound.contestUA.Npop, countyMvrs=0, stateMvrs=wantFromPool))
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

// get list of counties that this contest has
private fun counties(contestUA: ContestWithAssertions): List<String>? {
    var counties = contestUA.contest.info().metadata.get("CORLAcounties")
    if (counties == null) contestUA.contest.info().metadata.get("Counties")
    if (counties == null) return null
    if (counties.startsWith("["))
        counties = counties.drop(1).dropLast(1) // [county1, county2]
    return counties.split(",".toRegex()).dropLastWhile { it.isEmpty() }
}

/////////////////////////////////////////////////////////////////////////////////////

fun writeStrataData(topdir: String, strata: List<Stratum>) {
    // misc data by county / strata
    val outputFilename = "$topdir/${CountyAuditRecord.countyDataFile}"
    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    writer.write("county,   nmvrs, ballotCardCount\n") // TODO use new form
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
        stratumData.add( Stratum(countyName, population=npop, countyMvrs=countyMvrs, stateMvrs = nmvrs-countyMvrs, ))
    }
    reader.close()

    return stratumData
}