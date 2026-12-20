package org.cryptobiotic.rlauxe.co.election

import org.cryptobiotic.rlauxe.co.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.boulder.BoulderInput
import org.cryptobiotic.rlauxe.boulder.BoulderStatementOfVotes
import org.cryptobiotic.rlauxe.boulder.readBoulderSOVfromResourcePath
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import org.cryptobiotic.rlauxe.co.cvr.RedactionBoulder
import org.cryptobiotic.rlauxe.co.cvr.readCountyCvrs
import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.county.CountyInputNoCvrs
import org.cryptobiotic.rlauxe.co.county.CountyInputNoManifest

open class Co2023(val ac:String?=auditcenter): ElectionInput () {
    override val seed = "09175059342981586505"
    override val year = "2023"
    private val baseAc = "$ac/2023/coordinated"

    override val targetContestsFile = null
    override val generalCanonicalFile = "$baseAc/canonicalListFinal.csv"
    override val tabulateCountyFile = "$baseAc/tabulateCounty.csv"

    // TODO these are round specific
    override fun activityReportFile(round:Int?): String? = "$baseAc/round_${round ?: 2}/AuditActivityReport.xlsx"
    override fun mvrComparisonFile(round:Int?) = "$baseAc/round_${round ?: 2}/CVRtoAuditBoardInterpretationComparison.csv" // TODO CVRtoAuditBoardInterpretativeComparison-augmented.csv and CVRtoAuditBoardInterpretativeComparison-augmented2.csv
    override fun contestProgressFile(round:Int?) = "$baseAc/round_${round ?: 2}/contest.csv"
    override fun contestSelectionFile(round:Int?) = "$baseAc/round_${round ?: 2}/contestSelection.csv"
    override fun resultsReportFile(round:Int?) = "$baseAc/round_${round ?: 2}/AuditResultsReport.xlsx"

    private val manifestDir = "$baseAc/round_1" // 2023/coordinated/round_2/AuditResultsReport.xlsx
    private fun manifestFile(county: String): String {
        val noblanks = county.replace("\\s".toRegex(), "")
        return "$manifestDir/${noblanks}.csv"
    }

    override fun corlaCountyInput(countyName: String): CountyInput? {
        if (countyName == "Boulder") return Boulder23Input()
        if (missingManifests.contains(countyName)) return CountyInputNoManifest(countyName, year, 4211) // TODO get population
        if (!skipCounty(countyName)) return CountyInputNoCvrs(countyName, manifestFile(countyName), year)
        return null
    }
    // missing manifests; can be recreated for Simulations....
    val missingManifests = listOf("Delta", "Douglas", "Moffat", "Phillips", "Sedgwick", "Summit")
    // override fun skipCounties() = listOf("Delta", "Douglas", "Moffat", "Phillips", "Sedgwick", "Summit")

    // canonical contests and choices
    override fun canonicalContests() = canonicalContests
    private val canonicalContests: Map<String, CanonicalContest> by lazy {
        val result = initializeCanonicalContests()

        val extras = listOf(
            CanonicalContest(this, "Academy School District 20 Ballot Issue 4A", listOf("No/Against","Yes/For",)).addCounties(listOf("El Paso",))
        )
        extras.forEach { result[it.contestName] = it }

        addCandidates(result, "City of Commerce City Councilmember - Ward 3", listOf("Rich Trujillo",))
        addCandidates(result, "Deer Trail School District 26J Director of the Board of Education - 4 Year", listOf("John N. Sampson",))
        addCandidates(result, "Consolidated School District C-1 Board of Directors - At Large", listOf("Linda Elaine Brown",))
        // addCandidates(result, "West Grand School District 1-Jt Board of Directors", listOf("Bryon Charles Colvin",))
        addCandidates(result, "RF Mayor", listOf("Kelley Yutterman","Michael \"Scott\" Kerr",))
        addCandidates(result, "Wray City Council", listOf("Brad Rockwell","Benjamin Gardner",))

        result.remove("Bethune School District R-5 Recall Successor Candidate")
        result.remove("Board of Education Director - District 1")
        result.remove("City Council Ward 2")
        result.remove("City of Boulder Mayoral Candidates")
        result.remove("City of Las Animas City Clerk & Treasurer")
        result.remove("Dolores County School District RE-2J Board of Directors - District E")
        result.remove("Silverton School District No. 1 School Board Director")
        result.remove("Weld RE-8 School District Director District A")

        result.toSortedMap()
    }

    override fun contestNameCleanup(county: String, exportContestName: String): String {
        val countyInput = corlaCountyInput(county)
        return countyInput?.contestNameCleanup(exportContestName) ?: exportContestName
    }

    override fun candidateNameCleanup(county: String, exportCandidateName: String): String {
        return when (exportCandidateName) {
            "Bryon Charles Colvin" -> "Byron Charles Colvin"
            else -> {
                val countyInput = corlaCountyInput(county)
                countyInput?.candidateNameCleanup(exportCandidateName) ?: exportCandidateName
            }
        }
    }
}

class Boulder23Input(): BoulderInput {
    // 'Jorge ChÃ¡vez'

    val JorgeChavez = "Jorge Ch.{1,2}vez".toRegex() // "Lisa Escárcega" "Lisa EscÃ¡rcega'

    override val electionName = "Boulder2023"
    override val manifestSource = "$auditcenter/2023/coordinated/round_1/Boulder.csv"
    // /resources/data/cases/belgium/belgium2019/2019_chambre-des-représentants_Circonscription du Brabant wallon.json
    // "/resources/data/cases/boulder2023/Redacted-2023Coordinated-CVR.csv"
    override val cvrsSource = "/resources/data/cases/boulder2023/Redacted-2023Coordinated-CVR.csv"
    override val sovoSource = "/resources/data/cases/boulder2023/2023C-Boulder-County-Official-Statement-of-Votes.csv"
    val sovoRcvSource = "/resources/data/cases/boulder2023/2023C-Boulder-County-Official-Statement-of-Votes-RCV.csv"
    override val year = "2023"

    override fun readCorlaCvrs() = readCountyCvrs(cvrsSource, redaction = RedactionBoulder())

    override fun countyPopulation() = countyPopulation
    private val countyPopulation by lazy {
        readManifestEntries().totalCards
    }

    override fun sovo(): BoulderStatementOfVotes {
        val sovo = readBoulderSOVfromResourcePath(sovoSource, "Boulder2023")
        val sovoRcv = readBoulderSOVfromResourcePath(sovoRcvSource, "Boulder2023Rcv")
        return BoulderStatementOfVotes.combine(listOf(sovoRcv, sovo))
    }

    override fun contestNameCleanup(name: String): String {
        if (name == "City of Longmont - Mayor") return "City of Longmont Mayor"
        if (name.startsWith("Estes Park School")) return removeParen(name)
        if (name.startsWith("Thompson R2-J"))
            return removeParen(name.replace("R2-J", "R-2J"))
        return name
    }

    // 'Jorge ChÃ¡vez'
    override fun candidateNameCleanup(name: String): String {
        if (JorgeChavez.matches(name)) return "Jorge Chavez"
        return name
    }
}

