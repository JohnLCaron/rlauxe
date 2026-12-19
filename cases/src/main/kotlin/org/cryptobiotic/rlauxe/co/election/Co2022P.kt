package org.cryptobiotic.rlauxe.co.election

import org.cryptobiotic.rlauxe.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.county.CountyInputNoCvrs
import org.cryptobiotic.rlauxe.util.Locations.auditcenter

class Co2022P(val ac:String?=auditcenter): ElectionInput() {
    override val seed = "63454660390103169462"
    override val year = "2022p"

    override val targetContestsFile = null
    override val generalCanonicalFile = "$ac/2022/primary/2022PrimaryRLACounty-CandidateList.csv"
    override val tabulateCountyFile = "$ac/2022/primary/tabulate_county.csv"

    // TODO these are round specific
    override fun activityReportFile(round:Int?): String? = "$ac/2022/primary/round_${round ?: 2}/ActivityReport.xlsx"
    override fun mvrComparisonFile(round:Int?) = "$ac/2022/primary/round_${round ?: 2}/contest_comparison.csv"
    override fun contestProgressFile(round:Int?) = "$ac/2022/primary/round_${round ?: 2}/contest.csv"
    override fun contestSelectionFile(round:Int?) = "$ac/2022/primary/round_${round ?: 2}/contest_selection.csv"
    override fun resultsReportFile(round:Int?) = "$ac/2022/primary/round_${round ?: 2}/ResultsReport.xlsx"

    private val manifestDir = "$ac/2022/primary/round_1"
    private fun manifestFile(county: String): String {
        val noblanks = county.replace("\\s".toRegex(), "")
        return "$manifestDir/${noblanks}.csv"
    }

    //     val manifestdir: String,
    //    override val year: String,
    //    override val countyName: String,
    override fun corlaCountyInput(countyName: String): CountyInput =
        CountyInputNoCvrs(countyName, manifestFile(countyName), year)

    // canonical contests and choices
    override fun canonicalContests() = canonicalContests
    private val canonicalContests: Map<String, CanonicalContest> by lazy {
        val result = initializeCanonicalContests()

        // add these missing contests:
        val extras = listOf(
            CanonicalContest(this, "Adams County Assessor - DEM", listOf("Ken Musso",)).addCounties(listOf("Adams",))
        )
        extras.forEach { result[it.contestName] = it }

        // add these missing candidates:
        addCandidates(result, "Gilpin County Commissioner - District 2 - REP", listOf("Rick Wenzel"))

        result.toSortedMap()
    }

    // county round
    // just auditing in Arapahoe County ??
    // Arapahoe County - State Senator - District 27 - REP,county_wide_contest,in_progress,1,114629,16590,"""Tom Kim""",6325,0.03000000,0,0,0,0,0,0,0,1.03905000,0,133,133
    // State Senator - District 27 - REP,opportunistic_benefits,in_progress,1,88443,788,"""Tom Kim""",118,0.03000000,0,0,0,0,0,0,0,1.03905000,0,5462,5462

    // canon
    // Arapahoe,State Senator - District 27 - DEM,Tom Sullivan
    // Arapahoe,Arapahoe County - State Senator - District 27 - REP,"Tom Kim, JulieMarie A. Shepherd Macklin"
    // Douglas,State Senator - District 27 - DEM,Tom Sullivan
    // Douglas,State Senator - District 27 - REP,"Tom Kim, JulieMarie A. Shepherd Macklin"

    // same here - Garfield ??
    // Adams,Adams County - United States Senator - REP,"Ron Hanks, Joe O'Dea, Daniel Hendricks"
    // Gilpin,United States Senator - REP,"Ron Hanks, Joe O'Dea, Daniel Hendricks"
    // Garfield,Garfield County - United States Senator - REP,"Ron Hanks, Joe O'Dea, Daniel Hendricks"

    // ------------------------- checkContestTabulateHasCanonical
    //    missing choice  'Daniel Hendricks' in contestTab 'Garfield County - United States Senator - REP'


    override fun contestNameCleanup(county: String, name: String): String {

        val transform = when (county) {
            "Garfield" -> when (name) {
                else -> null
            }
            else -> null
        }
        if (transform != null) return transform

        // let counties have first pass as transform, then the general case
        return name
    }

    override fun candidateNameCleanup(county: String, name: String): String {
        return name
    }
}
