package org.cryptobiotic.rlauxe.co.election

import org.cryptobiotic.rlauxe.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.auditcenter.ManifestBatch
import org.cryptobiotic.rlauxe.co.county.*
import org.cryptobiotic.rlauxe.co.state.CountyManifest
import org.cryptobiotic.rlauxe.co.state.StateManifest
import org.cryptobiotic.rlauxe.auditcenter.ContestIDsByCounty
import org.cryptobiotic.rlauxe.util.Locations.auditcenter


open class Co2026P(val ac:String?=auditcenter): ElectionInput() {
    override val seed = "49006417086137856424"
    override val year = "2026p"

    override val targetContestsFile = "$ac/2026/primary/files/targetContestSelections.xlsx"
    override val generalCanonicalFile = "$ac/2026/primary/finalReports/CanonicalListOfContestsAndChoices.csv"
    override val tabulateCountyFile = "$ac/2026/primary/finalReports/CandidateVoteTotalsByCounty.csv"

    // TODO these are round specific
    override fun activityReportFile(round:Int?) = "$ac/2026/primary/finalReports/AuditActivityReport.xlsx"
    override fun contestProgressFile(round:Int?)  = "$ac/2026/primary/finalReports/ContestsListRound1.csv"
    override fun mvrComparisonFile(round:Int?) = "$ac/2026/primary/finalReports/CVRtoAuditBoardInterpretationComparison.csv"
    override fun contestSelectionFile(round:Int?) = "$auditcenter/2026/primary/finalReports/ContestMarginAndContestCVR-IDs-Round1.csv"
    override fun resultsReportFile(round:Int?) = "$ac/2026/primary/finalReports/AuditResultsReport.xlsx"


    val manifestDir = "$ac/2026/primary/files"
    val contestIDsByCountyFile = "$ac/2026/primary/finalReports/ContestIDsByCounty.csv" // only 2026 primary so far
    val canonicalCounties: List<String>
    val countyContests: Map<String, List<String>>

    init {
        val cibc = ContestIDsByCounty.readFromFile(contestIDsByCountyFile)
        canonicalCounties = cibc.map { Pair(it.county_name, it.county_id) }.sortedBy { it.second }.toMap().map{ it.key }
        val work = mutableMapOf<String, MutableList<String>>()
        cibc.forEach {
            val cclist = work.getOrPut(it.county_name) { mutableListOf() }
            cclist.add(it.contest_name)
        }
        countyContests = work
    }

    private fun manifestFile(county: String): String {
        val noblanks = county.replace("\\s".toRegex(), "")
        return "$manifestDir/$noblanks.csv"
    }

    override fun statewideManifest() = statewideManifest
    private val statewideManifest: StateManifest by lazy {
        val countyManifests = counties().map { county ->
            val countyInput = corlaCountyInput(county)!!
            val manifestEntries = countyInput.readManifestEntries()
            CountyManifest(county, manifestEntries.manifestBatches)
        }
        StateManifest(countyManifests)
    }

    //////////////////////////////////////////////////////

    override fun corlaCountyInput(countyName: String): CountyInput? {
        return when (countyName) {
            "Boulder" -> Boulder26PInput()
            "La Plata", "Morgan", "Weld" -> CountyInput2026p(countyName)
            "Alamosa" -> CountyInputNoCvrsAmended(
                countyName, manifestFile(countyName), year,
                listOf(ManifestBatch(countyName, 102, "139", 11, "Box 1"))
            )
            else -> CountyInputNoCvrs(countyName, manifestFile(countyName), year)
        }
    }

    // in canonical manifest order
    override fun counties() = canonicalCounties

    // canonical contests and choices
    override fun canonicalContests() = canonicalContests
    private val canonicalContests: Map<String, CanonicalContest> by lazy {
        val result = initializeCanonicalContests()

        // remove these contests
        result.remove("State Representative - District 7 (REP)")

        // add these missing candidates:
        addCandidates(result, "State Board of Education Member - Congressional District 7 - REP", listOf("Nick Morris"))

        result.toSortedMap()
    }

    override fun contestNameCleanup(county: String, name: String): String {
        return when (county) {
            "La Plata" -> when (name) {
                "Secretary of State" -> "Secretary of State - LBR"
                else -> name
            }
            else -> name
        }
    }

    override fun candidateNameCleanup(county: String, name: String): String {
        if (name.contains("Fiorino")) return "Paul Noel Fiorino"
        val changed = when (name) {
            "Keith Vieweg, Jr" -> "Keith Vieweg"
            "Paul Noël Fiorino" -> "Paul Noel Fiorino"
            else -> name
        }
        return changed
    }
}
