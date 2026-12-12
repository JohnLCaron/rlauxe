package org.cryptobiotic.rlauxe.co.input

import org.cryptobiotic.rlauxe.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.boulder.BoulderInput
import org.cryptobiotic.rlauxe.corla.GarfieldManifestEntries
import org.cryptobiotic.rlauxe.corla.ManifestEntries
import org.cryptobiotic.rlauxe.corlaInput.CountyInput
import org.cryptobiotic.rlauxe.corlaInput.CountyInputNoCvrs
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.corlacvr.RedactionBoulder
import org.cryptobiotic.rlauxe.corlacvr.readCountyCvrs
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import org.cryptobiotic.rlauxe.util.Locations.cases

class Co2024G(val ac:String?=auditcenter): StatewideInput() {
    override val seed = "53417960661093690826"
    override val year = "2024"

    override val targetContestsFile = "$ac/2024/general/targetedContests.xlsx"
    override val generalCanonicalFile = "$ac/2024/general/2024GeneralCanonicalList.csv"
    override val tabulateCountyFile = "$ac/2024/general/tabulateCounty.csv"

    // TODO these are round specific
    override fun activityReportFile(round:Int?) = "$ac/2024/general/round${round?:3}/ActivityReport${round ?: 3}.xlsx"
    override fun contestRoundFile(round:Int?)  = "$ac/2024/general/round${round ?: 3}/contest.csv"
    override fun mvrComparisonFile(round:Int?) = "$ac/2024/general/round${round ?: 3}/contestComparison.csv"
    override fun contestSelectionFile(round:Int?) = "$ac/2024/general/round${round ?: 3}/contestSelection.csv"
    override fun resultsReportFile(round:Int?) = "$ac/2024/general/round${round?:3}/ResultsReport${round ?: 3}.xlsx"

    val manifestDir = "$ac/2024/general"

    override fun manifestFile(county: String): String {
        val noblanks = county.replace("\\s".toRegex(), "")
        return "$manifestDir/${noblanks}BallotManifest.csv"
    }

    override fun skipCounties(countyName: String) = false

    override fun corlaCountyInput(countyName: String): CountyInput? {
        return when (countyName) {
            "Boulder" -> Boulder24Input()
            else -> CountyInputNoCvrs(countyName, manifestFile(countyName), year)
        }
    }

    // canonical contests and choices
    override fun canonicalContests(): Map<String, CanonicalContest> = canonicalContests
    private val canonicalContests by lazy {
        val result = initializeCanonicalContests()

        // add these missing contests:
        val extras = listOf(
            CanonicalContest(this, "Bannock Ballot Issue 6A", listOf("Yes", "No")).addCounties(listOf("Douglas")),
            CanonicalContest(this, "Spring Canyon Ballot Issue 6B", listOf("Yes", "No")).addCounties(listOf("Douglas")),
        )
        extras.forEach { result[it.contestName] = it }

        // remove these contests
        result.remove("La Plata County Surveyor")

        result.toSortedMap()
    }

    override fun contestNameCleanup(county: String, exportContestName: String): String {
        when (county) {
            "Broomfield" -> {
                if (exportContestName == "City and County of Broomfield Ballot Question 2G") return "Broomfield Ballot Question 2G"
            }
            else -> {}
        }

        return when (exportContestName) {
            "Justice of the Colorado Supreme Court - Berkenkotter" -> "Colorado Supreme Court Justice - Berkenkotter"
            "Justice of the Colorado Supreme Court - Boatright" -> "Colorado Supreme Court Justice - Boatright"
            "Justice of the Colorado Supreme Court - Marquez" -> "Colorado Supreme Court Justice - Marquez"
            "Colorado Court of Appeals Judge Román" -> "Colorado Court of Appeals Judge Roman"
            else -> exportContestName
        }
    }

    override fun candidateNameCleanup(county: String, exportCandidateName: String): String {
        if (Garcia.matches(exportCandidateName)) return "Claudia De la Cruz / Karina Garcia"

        return when (exportCandidateName) {
            "Randall Terry / Stephen E. Broden" -> "Randall Terry / Stephen E Broden"
            "Claudia De la Cruz / Karina García" -> "Claudia De la Cruz / Karina Garcia"
            // "Colorado Supreme Court Justice Márquez" -> "Colorado Supreme Court Justice Marquez"
            // "Colorado Court of Appeals Judge Román" -> "Colorado Court of Appeals Judge Roman"
            "Daniel Campaña" -> "Daniel Campana"
            else -> exportCandidateName
        }
    }

    companion object {
        val Garcia = "Claudia De la Cruz / Karina Garc.{1,2}a".toRegex()
    }

}

class Boulder24Input(): BoulderInput  {
    override val electionName= "Boulder-2024"
    override val manifestSource = "$auditcenter/2024/general/BoulderBallotManifest.csv"
    val cvrdir = "$cases/corla/2024/cvrs"
    override val cvrsSource = "$cvrdir/2024-Boulder-County-General-Redacted-Cast-Vote-Record.csv"
    override val sovoSource = "/resources/data/cases/boulder2024/2024G-Boulder-County-Official-Statement-of-Votes.csv"
    override val year = "2024"

    override fun readCorlaCvrs() = readCountyCvrs(cvrsSource, redaction = RedactionBoulder())

    override fun countyPopulation() = countyPopulation
    private val countyPopulation by lazy {
        readManifestEntries().totalCards
    }
}