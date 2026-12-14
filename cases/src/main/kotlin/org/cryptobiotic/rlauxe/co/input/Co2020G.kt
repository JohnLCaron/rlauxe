package org.cryptobiotic.rlauxe.co.input

import org.cryptobiotic.rlauxe.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.auditcenter.ManifestBatch
import org.cryptobiotic.rlauxe.auditcenter.readCountyManifestCsv
import org.cryptobiotic.rlauxe.co.auditcenter.TabulateCounty
import org.cryptobiotic.rlauxe.corla.GarfieldManifestEntries
import org.cryptobiotic.rlauxe.corla.ManifestEntries
import org.cryptobiotic.rlauxe.corlaCounty.CountyManifest
import org.cryptobiotic.rlauxe.corlaCounty.StateManifest
import org.cryptobiotic.rlauxe.corlaInput.CountyInput
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import org.cryptobiotic.rlauxe.util.Locations.cases
import kotlin.collections.plus

open class Co2020G(val ac:String?=auditcenter): StatewideInput() {
    override val seed = "92076602804272786701"
    override val year = "2020"

    override val targetContestsFile = "$ac/2020/general/targetContests.xlsx"
    override val generalCanonicalFile = "$ac/2020/general/canonicalTitleCase.csv"
    override val tabulateCountyFile = "$ac/2020/general/tabulate_county.csv"

    // TODO these are round specific
    override fun activityReportFile(round:Int?): String? = "$ac/2020/general/round_${round?:3}/activityReport.xlsx"
    override fun mvrComparisonFile(round:Int?) = "$ac/2020/general/round_${round?:3}/contestComparison.csv"
    override fun contestProgressFile(round:Int?) = "$ac/2020/general/round_${round?:3}/contest.csv"
    override fun contestSelectionFile(round:Int?) = "$ac/2020/general/round_${round?:3}/contest_selection.csv"
    override fun resultsReportFile(round:Int?) = "$ac/2020/general/round_${round?:3}/resultsReport.xlsx"

    val cvrsMissing = listOf("Baca", "Las Animas")
    val manifestDir = "$ac/2020/general/round_1"

    override fun manifestFile(county: String): String {
        val countyInput = corlaCountyInput(county)
        if (countyInput != null) return countyInput.manifestSource
        val noblanks = county.replace("\\s".toRegex(), "")
        return "${manifestDir}/manifest-${noblanks}.csv"
    }

    //////////////////////////////////////////////////////

    override fun corlaCountyInput(countyName: String): CountyInput? {
        if (cvrsMissing.contains(countyName)) return County2020InputNoCvrs(countyName)
        return if (counties().contains(countyName)) {
            County2020Input(countyName)
        } else null
    }

    // Gunnison was left out of the statewide manifest
    override fun statewideManifest() = statewideManifest
    val statewideManifest: StateManifest by lazy {
        val countyManifests = counties().filter { it != "Gunnison" }.map { county ->
            val mainfestList = readCountyManifestCsv(manifestFile(county))
            val correctedList = when (county) {
                /*"Douglas" -> mainfestList + listOf( // last is Douglas,1,GEN-2723,55,288
                    ManifestBatch(county, 1, "GEN-2045", 100, "?"),
                    ManifestBatch(county, 1, "GEN-2026", 30, "?"),
                ) */
                "Teller" ->
                    // Claude: Teller's posted manifest stops at batch 1-681, four batches (91 cards) short of what CORLA sampled;
                    // the state's batch_count_comparison.csv lists the missing batches, so we add them.
                    //    Teller,1,682,25,25,0
                    //    Teller,1,683,25,25,0
                    //    Teller,1,684,25,25,0
                    //    Teller,1,685,16,16,0
                    mainfestList + listOf(
                        ManifestBatch(county, 1, "682", 25, "16?"),
                        ManifestBatch(county, 1, "683", 25, "16?"),
                        ManifestBatch(county, 1, "684", 25, "16?"),
                        ManifestBatch(county, 1, "685", 16, "16?"),
                    )

                else -> mainfestList
            }
            CountyManifest(county, correctedList)
        }
        StateManifest(countyManifests)
    }

    ////////////////////////////////////////////////////////////////////////////
    override fun skipCounties() = listOf("San Juan")

    // add Gunnison cvr totals to countyTabsAllContests, since those are missing from the tabulateCountyFile file
    // Gunnison is in canonical list, just missing from county tabs and contestRound files.
    override fun countyTabsAllContests(): Map<String, Map<String, TabulateCounty>> = countyTabsAllContests
    private val countyTabsAllContests: Map<String, Map<String, TabulateCounty>> by lazy {
        // TODO where did we get this ?? I think Lori found it on Gunnison website ?? Should be added to auditcenter
        // Gunnison not in round file; hack in from the cvrs and merge
        // resources/resources/data/cases/corla/augmentedData/GunnisonTabs.csv
        val gunnisonTabs = TabulateCounty.readFromFile(
            "/home/stormy/dev/github/rla/rlauxe/cases/src/main/resources/resources/data/cases/corla/augmentedData/GunnisonTabs.csv",
            // "/home/joncifer/IdeaProjects/rlauxe/cases/src/main/resources/resources/data/cases/corla/augmentedData/GunnisonTabs.csv",
            this
        ) // TODO
        val otherTabs = super.countyTabsAllContests()
        otherTabs + gunnisonTabs
    }

    override val countyStrataMap: Map<String, Stratum> by lazy {
        val parent = super.countyStrataMap
        val amend = listOf(
            Stratum("Gunnison", population=11332, countyMvrs = 34, stateMvrs = 0),
            Stratum("San Juan", population=571, 0, 0),
        ).associateBy { it.strataName }
        parent + amend
    }

    // canonical contests and choices
    override fun canonicalContests() = canonicalContests
    private val canonicalContests: Map<String, CanonicalContest> by lazy {
        val result = initializeCanonicalContests()

        // add these missing contests:
        val extras = listOf(
            // Adams County Ballot Issue 1A=CanonicalContest(this, "Adams County Ballot Issue 1A", listOf("Yes","No",)).addCounties(listOf("Adams",))
            CanonicalContest(this, "Adams County Ballot Issue 1A", listOf("Yes/For", "No/Against",)).addCounties(listOf("Adams")),
            // probably fixed in cleanup ??
            // County Court Judge - Gunnison=CanonicalContest(this, "County Court Judge - Gunnison", listOf("Yes","No",)).addCounties(listOf("Gunnison",))
            // TODO CanonicalContest(this, "County Court Judge - Gunnison County - Burgemeister", listOf("Yes", "No")).addCounties(listOf("Gunnison",))
        )
        extras.forEach { result[it.contestName] = it }

        result.toSortedMap()
    }

    override val contestNc: Map<String, Int> by lazy {
        val parent = super.contestNc
        // hack-a-whack
        val addendum = mutableMapOf(
            "Gunnison County Commissioner - District 1" to 11316,
            "Gunnison County Commissioner - District 2" to 11316,
            "Gunnison County Court Judge - Burgemeister" to 11316,
            "Town of Marble - Board of Trustees" to 105,
            "Town of Marble Ballot Issue 2A" to 105,
        )
        parent + addendum
    }

    override fun contestNameCleanup(county: String, exportContestName: String): String = Delegate.contestCleanup(county, exportContestName)

    override fun candidateNameCleanup(county: String, exportCandidateName: String) = Delegate.candidateCleanup(county, exportCandidateName)

}

object Delegate {
    val MartinMendez = "Mart.{1,2}n Mendez".toRegex()
    val LisaEscarcega = "Lisa Esc.{1,2}rcega".toRegex() // "Lisa Escárcega" "Lisa EscÃ¡rcega'
    val CanonCity2A = "City of Ca.{1,2}on City - Question 2A".toRegex()
    val Villasenor = "District Court Judge - 8th Judicial District - Villase.{1,2}or".toRegex()

    fun contestCleanup(county: String, exportContestName: String): String {
            val transform = when (county) {
                "Adams" -> when (exportContestName) {
                    "Adams County Court - Flaum" -> "Adams County Court Judge - Flaum"
                    "Adams County Court - Kirby" -> "Adams County Court Judge - Kirby"
                    "ISSUE 1A" -> "Adams County Ballot Issue 1A"
                    "ISSUE 1B" -> "Adams County Ballot Issue 1B"
                    "Question 1C" -> "Adams County Ballot Issue 1C"
                    else -> null
                }

                "Alamosa" -> when (exportContestName) {
                    "Alamosa County Revenue Protection - 1A" -> "Alamosa County Ballot Question 1A"
                    "Alamosa County Ambulance District Revenue Protection - 6A" -> "Alamosa County Ambulance District Ballot Question 6A"
                    else -> null
                }

                "Archuleta" -> when (exportContestName) {
                    "Ballot Issue 7A" -> "Los Pinos Fire Protection District Ballot Issue 7A"
                    "Ballot Issue 6A" -> "Aspen Springs Metropolitan District Ballot Issue 6A"
                    else -> null
                }

                "Arapahoe" -> when (exportContestName) {
                    "Arapahoe County Court - Contiguglia" -> "Arapahoe County Court Judge - Contiguglia"
                    "Arapahoe County Court - Ollada" -> "Arapahoe County Court Judge - Ollada"
                    "Arapahoe County Court - Williford" -> "Arapahoe County Court Judge - Williford"
                    "Ballot Question 2A" -> "City of Englewood Ballot Question 2A"
                    "Ballot Issue 2B" -> "City of Englewood Ballot Issue 2B"
                    "Referred Ballot Question No. 3A" -> "City of Littleton Ballot Question 3A"
                    "Initiated Ballot Question No. 300" -> "City of Littleton Ballot Question 300"
                    "Ballot Issue 4C" -> "Arapahoe County School District #6 Littleton Public Schools Ballot Issue 4C"
                    "Ballot Issue 5A" -> "Byers School District 32J Ballot Issue 5A"
                    "Ballot Issue 4A" -> "Cherry Creek School District No. 5 Ballot Issue 4A"
                    "Ballot Issue 4B" -> "Cherry Creek School District No. 5 Ballot Issue 4B"
                    "Ballot Issue 5B" -> "Strasburg School District 31J Ballot Issue 5B"
                    "Ballot Issue 6A" -> "Sundance Hills Metro District Ballot Issue 6A"
                    "Ballot Issue 6B" -> "Sundance Hills Metro District Ballot Issue 6B"
                    else -> null
                }

                "Bent" -> when (exportContestName) {
                    "County Court Judge" -> "Bent County Court Judge - Vigil"
                    else -> null
                }

                "Boulder" -> when (exportContestName) {
                    "Boulder County Court" -> "Boulder County Court Judge - Martin" // could remove Judge
                    "City of Louisville City Council Ward 3 (1-Year Term)" -> "City of Louisville City Council Ward 3" // could remove after (
                    else -> null
                }

                "Chaffee" -> when (exportContestName) {
                    "Sales Tax On Retail Marijuana" -> "Town of Buena Vista Ballot Issue 2A" // could be switched
                    "Allow Retail Marijuana Stores" -> "Town of Buena Vista Ballot Question 2B"
                    else -> null
                }

                "Clear Creek" -> when (exportContestName) {
                    "County Court Judge" -> "Clear Creek County Court Judge - Jones"
                    else -> null
                }

                "Conejos" -> when (exportContestName) {
                    "Conejos County Commissoiner District 1" -> "Conejos County Commissioner - District 1"
                    "Conejos County Court Judge" -> "Conejos County Court Judge - Cortez"
                    else -> null
                }

                "Crowley" -> when (exportContestName) {
                    "Crowley County Court" -> "Crowley County Court Judge - Medina"
                    else -> null
                }

                "Delta" -> when (exportContestName) {
                    "Delta County Ballot Issue 1A - Public Safety Improvements Sales Tax (Back the Badge)" -> "Delta County Ballot Issue 1A"
                    "Town of Cedaredge Ballot Issue 2A - Establishment of retail and medical marijuana stores" -> "Town of Cedaredge Ballot Issue 2A"
                    "Town of Cedaredge Ballot Issue 2B - Retail marijuana sales tax" -> "Town of Cedaredge Ballot Issue 2B"
                    "Town of Paonia Ballot Issue 2C - Establishment of marijuana stores" -> "Town of Paonia Ballot Issue 2C"
                    "Town of Paonia Ballot Issue 2D - Levy of occupational tax on marijuana sales" -> "Town of Paonia Ballot Issue 2D"
                    else -> null
                }

                "Denver" -> when (exportContestName) {
                    "Court of Appeals Tow" -> "Colorado Court of Appeals Judge - Tow"
                    "Court of Appeals Welling" -> "Colorado Court of Appeals Judge - Welling"
                    "District Judge - 2nd Judicial District Baumann" -> "District Court Judge - 2nd Judicial District - Baumann"
                    "District Judge - 2nd Judicial District Egelhoff" -> "District Court Judge - 2nd Judicial District - Egelhoff"
                    "District Judge - 2nd Judicial District Elliff" -> "District Court Judge - 2nd Judicial District - Elliff"
                    "District Judge - 2nd Judicial District Jones" -> "District Court Judge - 2nd Judicial District - Jones"
                    "District Judge - 2nd Judicial District Vallejos" -> "District Court Judge - 2nd Judicial District - Vallejos"
                    "District Judge - 2nd Judicial District Leith" -> "District Court Judge - 2nd Judicial District/Probate - Leith"
                    "County Judge - Denver Faragher" -> "Denver County Court Judge - Faragher"
                    "County Judge - Denver Pallares" -> "Denver County Court Judge - Pallares"
                    "County Judge - Denver Rodarte" -> "Denver County Court Judge - Rodarte"
                    "County Judge - Denver Rudolph" -> "Denver County Court Judge - Rudolph"
                    "County Judge - Denver Schwartz" -> "Denver County Court Judge - Schwartz"
                    "County Judge - Denver Simonet" -> "Denver County Court Judge - Simonet"
                    "County Judge - Denver Spahn" -> "Denver County Court Judge - Spahn"
                    "Amendment B" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE" -> "Proposition EE (STATUTORY)"
                    "Proposition 113" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118" -> "Proposition 118 (STATUTORY)"
                    "Ballot Measure 2A" -> "City and County of Denver Ballot Measure 2A"
                    "Ballot Measure 2B" -> "City and County of Denver Ballot Measure 2B"
                    "Ballot Measure 2C" -> "City and County of Denver Ballot Measure 2C"
                    "Ballot Measure 2D" -> "City and County of Denver Ballot Measure 2D"
                    "Ballot Measure 2E" -> "City and County of Denver Ballot Measure 2E"
                    "Ballot Measure 2F" -> "City and County of Denver Ballot Measure 2F"
                    "Ballot Measure 2G" -> "City and County of Denver Ballot Measure 2G"
                    "Ballot Measure 2H" -> "City and County of Denver Ballot Measure 2H"
                    "Ballot Measure 2I" -> "City and County of Denver Ballot Measure 2I"
                    "Ballot Measure 2J" -> "City and County of Denver Ballot Measure 2J"
                    "Ballot Measure 4A" -> "Denver Public Schools (School District No. 1) Ballot Measure 4A"
                    "Ballot Measure 4B" -> "Denver Public Schools (School District No. 1) Ballot Measure 4B"
                    else -> null
                }

                "Douglas" -> when (exportContestName) {
                    "Representative to the United States Congress - District 4" -> "Representative to the 117th United States Congress - District 4"
                    "Representative to the United States Congress - District 6" -> "Representative to the 117th United States Congress - District 6"
                    "Regent University of Colorado - Congressional District 6" -> "Regent of the University of Colorado - Congressional District 6"
                    "Castle Rock Councilmember District 1" -> "Town of Castle Rock Councilmember - District 1"
                    "Castle Rock Councilmember District 2" -> "Town of Castle Rock Councilmember - District 2"
                    "Castle Rock Councilmember District 4" -> "Town of Castle Rock Councilmember - District 4"
                    "Castle Rock Councilmember District 6" -> "Town of Castle Rock Councilmember - District 6"
                    "City of Littleton Initiated Ballot Question 300" -> "City of Littleton Ballot Question 300"
                    "City of Littleton Referred Ballot Question 3A" -> "City of Littleton Ballot Question 3A"
                    else -> null
                }

                "Eagle" -> when (exportContestName) {
                    "Candidates for Town Council" -> "Town of Avon Town Council"
                    "Eagle County Court" -> "Eagle County Court Judge - Olguin-Fresquez"
                    "Ballot Issue 1A - Sustaining Existing Levels of County Revenue from Future State Imposed Reductions in Residential Assessed V..." -> "Eagle County Ballot Issue 1A"
                    "Ballot Issue 2E - Sustaining Existing Levels of Town of Avon Revenue from Future State Imposed Reductions in Residential Asse..." -> "Town of Avon Ballot Issue 2E"
                    "Ballot Question 2F - Avon Home Rule Charter Amendment Regarding Council Compensation." -> "Town of Avon Ballot Question 2F"
                    "Ballot Issue 2A" -> "Town of Eagle Ballot Issue 2A"
                    "Ballot Issue 2B" -> "Town of Eagle Ballot Issue 2B"
                    "Town of Eagle Proposed Downtown Development Authority Ballot Question 2C" -> "Town of Eagle Ballot Question 2C"
                    "Town of Gypsum Ballot Issue No. 2D" -> "Town of Gypsum Ballot Issue 2D"
                    "Ballot Issue 2G - Sustaining Existing Levels of Town Revenue from Future State Imposed Reductions in Residential Assessed Val..." -> "Town of Vail Ballot Issue 2G"
                    "Eagle County School District Ballot Issue 5B:" -> "Eagle County School District Re50J Ballot Issue 5B"
                    else -> null
                }

                "El Paso" -> when (exportContestName) {
                    "El Paso County Court - Findorff" -> "El Paso County Court Judge - Findorff"
                    "El Paso County Court - Gerhart" -> "El Paso County Court Judge - Gerhart"
                    else -> null
                }

                "Fremont" -> {
                    when  {
                        CanonCity2A.containsMatchIn(exportContestName) -> "City of Canon City Ballot Question 2A"
                        exportContestName == "Fremont County Board of County Commissioners - District 1" -> "Fremont County Commissioners - District 1"
                        exportContestName == "Fremont County Board of County Commissioners - District 3" -> "Fremont County Commissioners - District 3"
                        exportContestName == "FREMONT COUNTY - ISSUE 1A - EXTENSION OF 1% SHERIFF'S TAX" -> "Fremont County Ballot Issue 1A"
                        exportContestName == "DEER MOUNTAIN FIRE PROTECTION DISTRICT - ISSUE 6A - MILL LEVY INCREASE" -> "Deer Mountain Fire Protection District Ballot Issue 6A"
                        else -> null
                    }
                }

                "Garfield" -> when (exportContestName) {
                    "Princess Khadijah Maryam Jacob-Fambro/Khadijah Maryam Jacob" -> "Princess Khadijah Maryam Jacob-Fambro / Khadijah Maryam Jacob Sr"
                    "Representative to the 117th US Congress Dist 3" -> "Representative to the 117th United States Congress - District 3"
                    "Board of Education District 3" -> "State Board of Education Member - Congressional District 3"
                    "State Senate District 8" -> "State Senator - District 8"
                    "County Commissioner District 2" -> "Garfield County Commissioner - District 2"
                    "County Commissioner District 3" -> "Garfield County Commissioner - District 3"
                    "Colorado Supreme Court- Hart" -> "Justice of the Colorado Supreme Court - Hart"
                    "Colorado Supreme Court-Samour" -> "Justice of the Colorado Supreme Court - Samour"
                    "Court of Appeals-Tow" -> "Colorado Court of Appeals Judge - Tow"
                    "Court of Appeals-Welling" -> "Colorado Court of Appeals Judge - Welling"
                    "9th Judicial Judge-Lynch" -> "District Court Judge - 9th Judicial District - Lynch"
                    "Amendment B - Local District Funding" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C - Gaming" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76 - Citizen to Vote" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77  -Towns and Gaming" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE - Taxes on Vaping" -> "Proposition EE (STATUTORY)"
                    "Proposition 113- Popular Vote" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114 - Gray Wolf" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115 - Late term abortion" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116-State Income Tax Rate Reduction" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117 - New Enterprise" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118 - Paid FMLA" -> "Proposition 118 (STATUTORY)"
                    "Issue 2A Glenwood Springs" -> "City of Glenwood Springs Ballot Issue 2A"
                    "Issue 5B Eagle School District RE50J" -> "Eagle County School District Re50J Ballot Issue 5B"
                    "Issue 6A Glenwood Springs Rural Fire" -> "Glenwood Springs Rural Fire Protection District Ballot Issue 6A"
                    "Issue 7A Colorado River Water Consveration Dist" -> "Colorado River Water Conservation District Ballot Issue 7A"
                    "Issue 7B Carbondale & Rural Fire Protection" -> "Carbondale and Rural Fire Protection District Ballot Issue 7B"
                    else -> null
                }

                "Gilpin" -> when (exportContestName) {
                    "Gilpin County Issue 1A" -> "Gilpin County Ballot Issue 1A"
                    "Gilpin County Issue 1B" -> "Gilpin County Ballot Issue 1B"
                    "City of Black Hawk Question 2A" -> "City of Black Hawk Ballot Question 2A"
                    "City of Central Question 2B" -> "City of Central Ballot Question 2B"
                    "Gilpin County RE-1 School District Issue 4A" -> "Gilpin County RE-1 School District Ballot Issue 4A,"
                    "Gilpin County Library District Issue 6A" -> "Gilpin County Library District Ballot Issue 6A"
                    else -> null
                }

                "Gunnison" -> when (exportContestName) {
                    //"Gunnison County Commissioner - District 1" -> "Gunnison County Commissioner - District 1"
                    //"Gunnison County Commissioner - District 2" -> "Gunnison County Commissioner - District 2"
                    //"Town of Marble - Board of Trustees" -> "Town of Marble - Board of Trustees"
                    "County Court Judge - Gunnison County - Burgemeister" -> "Gunnison County Court Judge - Burgemeister"
                    else -> null
                }

                "Jackson" -> when {
                    Villasenor.containsMatchIn(exportContestName) -> "District Court Judge - 8th Judicial District - Villasenor"
                    exportContestName == "Jackson County Commissioner Dist 2" -> "Jackson County Commissioner - District 2"
                    exportContestName == "Jackson County Commissioner Dist 3" -> "Jackson County Commissioner - District 3"
                    exportContestName == "Justice of the Colorado Supreme Court - Samour" -> "Jackson - Justice of the Colorado Supreme Court - Samour" // diverted target
                    else -> null
                }

                "Jefferson" -> when (exportContestName) {
                    "Jefferson County Court - Burback" -> "Jefferson County Court Judge - Burback"
                    "Jefferson County Court - Carpenter" -> "Jefferson County Court Judge - Carpenter"
                    "Jefferson County Court - Moore" -> "Jefferson County Court Judge - Moore"
                    "Jefferson County Court - Sargent" -> "Jefferson County Court Judge - Sargent"
                    "Amendment B - SCR20-001 Property Tax" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C - HCR20-1001 Bingo Raffles" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76 - Citizenship Qualification of Electors" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77 - Gaming Limits" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE - HB20-1427 Cigarette Tobacco and Nicotine Products Tax" -> "Proposition EE (STATUTORY)"
                    "Proposition 113 - National Popular Vote" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114 - Restoration of Grey Wolves" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115 - Prohibition on Late-Term Abortions" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116 - State Income Tax Rate Reduction" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117 - Voter Approval Requirement for Fee-Based Enterprises" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118 - Paid Family and Medical Leave Insurance Program" -> "Proposition 118 (STATUTORY)"
                    "City of Littleton Referred Ballot Question 3A" -> "City of Littleton Ballot Question 3A"
                    "City of Littleton Initiated Ballot Question 300" -> "City of Littleton Ballot Question 300"
                    "Lookout Mounatin Water District Ballot Issue 6B" -> "Lookout Mountain Water District Ballot Issue 6B"
                    else -> null
                }

                "Kiowa" -> when (exportContestName) {
                    "2A TOWN OF EADS TABOR QUESTION" -> "Town of Eads Ballot Question 2A,"
                    "Proposition 117 (STATUTORY)" -> "Kiowa - Proposition 117 (STATUTORY)"
                    //                 "Kiowa - Proposition 117 (STATUTORY)" -> "Proposition 117 (STATUTORY)" // single county target

                    else -> null
                }

                "Lake" -> when (exportContestName) {
                    "County Court Judge - Lake - Shamis" -> "Lake County Court Judge - Shamis"
                    else -> null
                }

                "La Plata" -> when (exportContestName) {
                    "Durango School District 9-R" -> "Durango School District 9-R Ballot Issue 4A"
                    else -> null
                }

                "Larimer" -> when (exportContestName) {
                    "County Commissioner - District 2" -> "Larimer County Commissioner - District 2"
                    "County Commissioner - District 3" -> "Larimer County Commissioner - District 3"
                    "County Court Judge - Larimer - Berenato" -> "Larimer County Court Judge - Berenato"
                    "County Court Judge - Larimer - Ecton" -> "Larimer County Court Judge - Ecton"
                    "County Court Judge - Larimer - Lehman" -> "Larimer County Court Judge - Lehman"
                    else -> null
                }

                "Lincoln" -> when (exportContestName) {
                    "Amendment B" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE" -> "Proposition EE (STATUTORY)"
                    "Proposition 113" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118" -> "Proposition 118 (STATUTORY)"
                    "Colorado Supreme Court Justice - Hart" -> "Lincoln - Justice of the Colorado Supreme Court - Hart" // diverted target
                    //                 "Lincoln - Justice of the Colorado Supreme Court - Hart" -> "Justice of the Colorado Supreme Court - Hart"// single county target
                    else -> null
                }

                "Logan" -> when (exportContestName) {
                    "County Court Judge - Logan - Brammer" -> "Logan County Court Judge - Brammer"
                    "Frenchman Groundwater Management District Referred Ballot Issue 7A" -> "Frenchman Groundwater Management District Ballot Issue 7A"
                    else -> null
                }

                "Mesa" -> {
                    if (exportContestName.startsWith("BALLOT ISSUE 6A"))
                        return "Redlands 360 Metropolitan District No. 1 Ballot Issue ${exportContestName.substring(13)}"
                    if (exportContestName.startsWith("BALLOT ISSUE 6B"))
                        return "Redlands 360 Metropolitan District No. 9 Ballot Issue ${exportContestName.substring(13)}"

                    when (exportContestName) {
                        "Mesa County Court - Grattan" -> "Mesa County Court Judge - Grattan"
                        "Mesa County Court - Henderson" -> "Mesa County Court Judge - Henderson"
                        "Ballot Question 6AA Formation of District Redlands 360 Metropolitan District No. 1" -> "Redlands 360 Metropolitan District No. 1 Ballot Question 6AA"
                        "BALLOT QUESTION 6BA" -> "Redlands 360 Metropolitan District No. 9 Ballot Question 6BA"
                        else -> null
                    }
                }

                "Mineral" -> when (exportContestName) {
                    "Mineral County Court" -> "Mineral County Court Judge - Acheson"
                    else -> null
                }

                "Moffat" -> when (exportContestName) {
                    "Ciyt of Craig Ballot Question 2D" -> "City of Craig Ballot Question 2D"
                    else -> null
                }

                "Montrose" -> when (exportContestName) {
                    "County Commissioner - District 1" -> "Montrose County Commissioner - District 1"
                    "County Commissioner - District 3" -> "Montrose County Commissioner - District 3"
                    "County Surveyor" -> "Montrose County Surveyor"
                    else -> null
                }

                "Morgan" -> when (exportContestName) {
                    "Brush RE-2J School District BALLOT ISSUE" -> "Brush RE-2J School District Ballot Issue 3D"
                    else -> null
                }

                "Otero" -> when (exportContestName) {
                    "Ballot Question 2A" -> "City of La Junta Ballot Question 2A"
                    "General Obligation Bonds" -> "Rocky Ford School District R-2 Ballot Question 4A" // probably
                    else -> null
                }

                "Ouray" -> when (exportContestName) {
                    "Ouray County Court Judge" -> "Ouray County Court Judge - Martin"
                    else -> null
                }

                "Park" -> when (exportContestName) {
                    "Amendment B" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE" -> "Proposition EE (STATUTORY)"
                    "Proposition 113" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118" -> "Proposition 118 (STATUTORY)"
                    else -> null
                }

                "Phillips" -> when (exportContestName) {
                    "Mayor, Town of Holyoke" -> "City of Holyoke Mayor,"
                    "City Council Member, Town of Holyoke" -> "City of Holyoke Council Member"
                    "Phillips County Court - Killin" -> "Phillips County Court Judge - Killin"
                    "Frenchman Groundwater Management District Referred Ballot Issue 7A" -> "Frenchman Groundwater Management District Ballot Issue 7A"
                    else -> null
                }

                "Pitkin" -> when (exportContestName) {
                    "Mayor" -> "Town of Snowmass Village Mayor"
                    "Town Council" -> "Town of Snowmass Village Town Council"
                    "City of Aspen - Extension of Existing 0.3% Sales Tax for Educational Purposes Ballot Issue 2B:" -> "City of Aspen Ballot Issue 2B"
                    else -> null
                }

                "Prowers" -> when (exportContestName) {
                    "Amendment C (CONSTITUTIONAL)" -> "Prowers - Amendment C (CONSTITUTIONAL)" // diverted target
                    //                 "Prowers - Amendment C (CONSTITUTIONAL)" -> "Amendment C (CONSTITUTIONAL)" // single county target
                    else -> null
                }

                "Pueblo" -> when (exportContestName) {
                    "Extension of the One-Half Cent Sales Tax for Economic Development Question 2A" -> "City of Pueblo Ballot Issue 2A"
                    "Pueblo County School District 70 Issue 4A" -> "Pueblo County School District 70 Ballot Issue 4A"
                    else -> null
                }

                "Rio Blanco" -> when (exportContestName) {
                    "Term limits for Assessor Ballot Issue 1A" -> "Rio Blanco County Ballot Issue 1A"
                    "Term limits for Clerk and Recorder Ballot Issue 1B" -> "Rio Blanco County Ballot Issue 1B"
                    "Term limits for County Commissioners Ballot Issue 1C" -> "Rio Blanco County Ballot Issue 1C"
                    "Term limits for Coroner Ballot Issue 1D" -> "Rio Blanco County Ballot Issue 1D"
                    "Term limits for Sheriff Ballot Issue 1E" -> "Rio Blanco County Ballot Issue 1E"
                    "Term limits for Treasurer Ballot Issue 1F" -> "Rio Blanco County Ballot Issue 1F"
                    "South Routt School District Ballot Issue 5A" -> "RE3 South Routt School District Ballot Issue 5A"
                    else -> null
                }

                "Routt" -> when (exportContestName) {
                    "Eagle County School District Ballot Issue 5B" -> "Eagle County School District Re50J Ballot Issue 5B"
                    "South Routt School District Ballot Issue 5A" -> "RE3 South Routt School District Ballot Issue 5A"
                    else -> null
                }

                "San Miguel" -> when (exportContestName) {
                    "Amendment B" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE" -> "Proposition EE (STATUTORY)"
                    "Proposition 113" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118" -> "Proposition 118 (STATUTORY)"
                    else -> null
                }

                "Sedgwick" -> when (exportContestName) {
                    "Sedgwick County Court" -> "Sedgwick County Court Judge - Dolezal"
                    "Amendment B" -> "Amendment B (CONSTITUTIONAL)"
                    "Amendment C" -> "Amendment C (CONSTITUTIONAL)"
                    "Amendment 76" -> "Amendment 76 (CONSTITUTIONAL)"
                    "Amendment 77" -> "Amendment 77 (CONSTITUTIONAL)"
                    "Proposition EE" -> "Proposition EE (STATUTORY)"
                    "Proposition 113" -> "Proposition 113 (STATUTORY)"
                    "Proposition 114" -> "Proposition 114 (STATUTORY)"
                    "Proposition 115" -> "Proposition 115 (STATUTORY)"
                    "Proposition 116" -> "Proposition 116 (STATUTORY)"
                    "Proposition 117" -> "Proposition 117 (STATUTORY)"
                    "Proposition 118" -> "Proposition 118 (STATUTORY)"
                    else -> null
                }

                "Summit" -> when (exportContestName) {
                    "Summit County Court - Casias" -> "Summit County Court Judge - Casias"
                    else -> null
                }

                "Teller" -> when (exportContestName) {
                    "City Councilmember" -> "City of Woodland Park Councilmember"
                    "Northeast Teller County Fire Protection District 7A" -> "Northeast Teller County Fire Protection District Ballot Issue 7A"
                    "Amendment C (Constitutional) " -> "Teller - Amendment C (CONSTITUTIONAL)" // diverted target
                    "Amendment 77 (Constitutional)" -> "Teller - Amendment 77 (CONSTITUTIONAL)"
                    //                 "Teller - Amendment C (CONSTITUTIONAL)" -> "Amendment C (Constitutional) " // single county target
                    //                "Teller - Amendment 77 (CONSTITUTIONAL)" -> "Amendment 77 (Constitutional)"
                    else -> null
                }

                "Washington" -> when (exportContestName) {
                    "Brush RE-2J School District BALLOT ISSUE" -> "Brush RE-2J School District Ballot Issue 3D"
                    "Proposition EE (Statutory)" -> "Washington - Proposition EE (STATUTORY)" // diverted target
                    //                 "Washington - Proposition EE (STATUTORY)" -> "Proposition EE (Statutory)" // single county target
                    else -> null
                }

                "Weld" -> when (exportContestName) {
                    else -> null
                }

                "Yuma" -> when (exportContestName) {
                    "County Court Judge - Yuma" -> "Yuma County Court Judge - Jones"
                    "BALLOT ISSUE 5A:  GENERAL OBLIGATION BONDS" -> "Holyoke School District RE-1J Ballot Issue 5A"
                    else -> null
                }

                else -> null
            }
            if (transform != null) return transform

            // let counties have first pass as transform, then the general case
            return when (exportContestName) {
                "Supreme Court Hart",
                "Colorado Supreme Court Justice - Hart" -> "Justice of the Colorado Supreme Court - Hart"
                "Supreme Court Samour",
                "Colorado Supreme Court Justice - Samour" -> "Justice of the Colorado Supreme Court - Samour"
                else -> exportContestName
            }
        }

        fun candidateCleanup(county: String, exportCandidateName: String): String {

            val transform = when {
                LisaEscarcega.matches(exportCandidateName) -> "Lisa Escarcega"
                else -> null
            }
            if (transform != null) return transform

            return when (county) {
                "Adams" -> when  {
                    MartinMendez.matches(exportCandidateName) -> "Martin Mendez"
                    else -> exportCandidateName
                }
                "Arapahow" -> when  {
                    LisaEscarcega.matches(exportCandidateName) -> "Lisa Escarcega"
                    else -> exportCandidateName
                }
                "Cheyenne" -> when (exportCandidateName) {
                    "Todd Cella / Timothy Byran Cella" -> "Todd Cella / Timothy Bryan Cella"
                    "Danny Skelley" -> "Danny Skelly"
                    else -> exportCandidateName
                }
                "Douglas" -> when (exportCandidateName) {
                    "Princess Khadijah Maryam Jacob-Fambro / Khadijah Maryam Jaco" -> "Princess Khadijah Maryam Jacob-Fambro / Khadijah Maryam Jacob Sr."
                    else -> exportCandidateName
                }
                "Garfield" -> when (exportCandidateName) {
                    "Princess Khadijah Maryam Jacob-Fambro/Khadijah Maryam Jacob" -> "Princess Khadijah Maryam Jacob-Fambro / Khadijah Maryam Jacob Sr."
                    else -> exportCandidateName
                }
                "San Miguel" -> when {
                    exportCandidateName.contains("Kieffer") && exportCandidateName.contains("Parrino") -> "Chris \"Kieffer\" Parrino"
                    else -> exportCandidateName
                }
                "Sedgwick" -> when (exportCandidateName) {
                    "Todd Cella / Bryan Cella" -> "Todd Cella / Timothy Bryan Cella"
                    else -> exportCandidateName
                }
                "Teller" -> when (exportCandidateName) {
                    "Kasey Wells" -> "Kasey Wells / Rachel Wells"
                    "Todd Cella" -> "Todd Cella / Timothy Bryan Cella"
                    "Tom Hoefling" -> "Tom Hoefling / Andy Prior"
                    else -> exportCandidateName
                }
                else -> exportCandidateName
            }
        }

}


class County2020Input(
    override val countyName: String,
): CountyInput {
    val countyNameZ = countyName.replace(" ", "")
    val cvrdir = "$cases/corla/2020/cvrs"

    override val electionName = "${countyName}2020"
    override val manifestSource = if (countyName == "Gunnison") "$manifestDir/Manifest-${countyNameZ}.csv"
    else "$manifestDir/manifest-${countyNameZ}.csv"
    override val cvrsSource = "$cvrdir/$countyName.csv"
    override val year = "2020"

    override fun readManifestEntries(): ManifestEntries {
        if (countyName == "Garfield") {
            return GarfieldManifestEntries(manifestSource)
        }

        var result = super.readManifestEntries()
        if (countyName == "Douglas") {
            // Douglas,1,Gen-2026,30,295 must be Douglas,1,GEN-2026,30,295
            // Douglas,1,GEn-2045,100,299
            result = result.uppercase()
        }
        return result
    }

    override fun countyPopulation() = countyPopulation
    private val countyPopulation by lazy {
        readManifestEntries().totalCards
    }
    companion object {
        val manifestDir = "$auditcenter/2020/general/round_1"
    }
}

class County2020InputNoCvrs(
    override val countyName: String,
): CountyInput {
    val countyNameZ = countyName.replace(" ", "")
    override fun hasCvrs() = false

    override val electionName = "${countyName}2020"
    override val manifestSource = if (countyName == "Gunnison") "$manifestDir/Manifest-${countyNameZ}.csv"
    else "$manifestDir/manifest-${countyNameZ}.csv"
    override val cvrsSource = "NONE"
    override val year = "2020"

    override fun readManifestEntries(): ManifestEntries {
        if (countyName == "Garfield") {
            return GarfieldManifestEntries(manifestSource)
        }
        var result = super.readManifestEntries()
        if (countyName == "Douglas") {
            // Douglas,1,Gen-2026,30,295 must be Douglas,1,GEN-2026,30,295
            // Douglas,1,GEn-2045,100,299
            result = result.uppercase()
        }
        return result
    }

    override fun countyPopulation() = countyPopulation
    private val countyPopulation by lazy {
        readManifestEntries().totalCards
    }

    companion object {
        val manifestDir = "$auditcenter/2020/general/round_1"
    }
}

