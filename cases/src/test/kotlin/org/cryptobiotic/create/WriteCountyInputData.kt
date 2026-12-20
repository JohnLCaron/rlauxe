package org.cryptobiotic.create

import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.co.state.CorlaStateContestInfoBuilder
import org.cryptobiotic.rlauxe.co.county.CorlaCountyElection
import org.cryptobiotic.rlauxe.co.county.ElectionVariantEnum
import org.cryptobiotic.rlauxe.co.county.*
import org.cryptobiotic.rlauxe.co.election.*
import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.election.Statewide2020Redacted
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.cvr.CardStyleId
import org.cryptobiotic.rlauxe.co.cvr.CorlaCountyCvrsIF
import org.cryptobiotic.rlauxe.co.cvr.CvrCardStyle
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.util.Stopwatch
import java.io.File
import kotlin.io.path.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class WriteCountyInputData {
    val baseSummaryData = "src/main/resources/resources/data/cases/corla/countySummaryData"

    @Test
    fun testOneCounty() {
        val county = "Otero"
        val stateInput = Statewide2020Redacted()
        val countyInput = stateInput.corlaCountyInput(county)
        if (countyInput != null) {
            val data = makeCountyInputData(county, stateInput, countyInput)
            println("made ${data}")
        }
    }

    @Test
    fun writeOneState() {
        writeCountyData(Co2020G())
    }

    @Test
    fun copy2020Cvrs() {
        val baseOutput = "/home/stormy/rla/temp/Cvra2020"
        validateOutputDir(Path(baseOutput))

        val stateInput = Co2020G()
        stateInput.counties().forEach { county ->
            val countyInput = stateInput.corlaCountyInput(county)
            if (countyInput != null) {
                val sourceFile = countyInput.cvrsSource
                val targetFile = "$baseOutput/$county.csv"
                println("copy $sourceFile to $targetFile")

                try {
                    File(sourceFile).copyTo(File(targetFile), overwrite = true)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    @Test
    fun writeAllStateInput() {
        writeCountyData(Co2020G())
        writeCountyData(Statewide2020Redacted())
        //writeCountyData(Co2022P())
        // writeCountyData(Co2023())
        writeCountyData(Co2024G())
        // writeCountyData(Co2025())
        writeCountyData(Co2026P())
        //writeCountyData(Co2026PMerged())
        // writeCountyData(Co2026PwithCvrs())
    }

    // ourRedactByPrecinct written by TestAnonScenarios
    fun writeCountyData(stateInput: ElectionInput) { // }, ourRedactByPrecinct: Map<String, RedactionCount>) {
        // stateInput.counties().forEach { county -> println("'$county',")}
        val stopwatch = Stopwatch()
        val data = mutableListOf<CountyInputData>()
        stateInput.counties().forEach { county ->
            val countyInput = stateInput.corlaCountyInput(county)
            if (countyInput != null) {
                data.add(makeCountyInputData(county, stateInput, countyInput))
                println("made ${data.last()}")
            }
        }
        val filename = "$baseSummaryData/${stateInput.name()}.csv"
        writeCountyInputData(filename, data)
        println("wrote ${data.size} counties to $filename $stopwatch")
        println("that took $stopwatch")

        data.sortedBy {it.county}.forEach { println(it)}
        val roundtrip = readCountyInputData(filename)
        assertEquals(data.sortedBy {it.county} , roundtrip)
    }

    fun makeCountyInputData(county: String, stateInput: ElectionInput, countyInput: CountyInput): CountyInputData {
        val manifest = countyInput.readManifestEntries()

        return if (countyInput.hasCvrs()) {
            val contestBuilder = CorlaStateContestInfoBuilder(stateInput)
            val countyElection = CorlaCountyElection(countyInput, stateInput, contestBuilder, MvrSource.testPrivateMvrs,
                ElectionVariantEnum.OnePool)

            val corlaCvrs = countyElection.corlaCvrs
            val manifestCounts = manifest.manifestCounts(corlaCvrs)

            CountyInputData(
                county,
                manifestCount = manifestCounts.totalEntries,
                unredactedCvrs = corlaCvrs.unredactedCvrs(),
                redactedCvrs = corlaCvrs.redactedCvrs(),
                cvrInManifest = manifestCounts.countCvrsInManifest,
                cvrNoManifest = manifestCounts.cvrNoManifest,
                manifestNoCvr = manifestCounts.manifestNoCvr,
                minCards = -1,
                countBlankPrecincts = corlaCvrs.countBlankPrecincts(),
                ballotStylesUnique = corlaCvrs.ballotStyleUnique(),
                ballotStyleMin = corlaCvrs.cardStyles().minOf { it.ncards },
                precinctStyleMin = findPrecinctStyleMin(corlaCvrs), // maybe "rare_cards" would be more useful
            )
        } else {
            CountyInputData(
                county,
                manifestCount = manifest.totalCards,
                unredactedCvrs = -1,
                redactedCvrs = -1,
                cvrInManifest = -1,
                cvrNoManifest = -1,
                manifestNoCvr = -1,
                minCards = -1,
                countBlankPrecincts = -1,
                ballotStylesUnique = false,
                ballotStyleMin = -1,
                precinctStyleMin = -1
            )
        }
    }
}

fun findPrecinctStyleMin(corlaCvrs: CorlaCountyCvrsIF): Int {

    class UniqueContests() {
        val contests = mutableMapOf<Set<Int>, Int>() // count unique contests within the precinct
        var ncards = 0
        var styleMap = emptyMap<String, Int>()

        fun convert(ballotType:String, cardStyleMap: Map<CardStyleId, CvrCardStyle>) {
            styleMap = contests.mapKeys { cardStyleMap[CardStyleId(ballotType, it.key)]?.cardStyle ?: "unknown" }
        }
    }

    val styleCounters = mutableMapOf<Pair<String, String>, UniqueContests>()
    corlaCvrs.cvrs().forEach { cvr ->
        val id = Pair(cvr.ballotType, cvr.precinctPortion ?: "none")
        val unique = styleCounters.getOrPut(id) { UniqueContests() }
        val count = unique.contests.getOrDefault(cvr.contests(), 0)
        unique.contests[cvr.contests()] = count + 1
        unique.ncards++
    }
    styleCounters.forEach { it.value.convert(it.key.first, corlaCvrs.cardStyleMap()) }

    return styleCounters.values.minOf { it.ncards }
}

