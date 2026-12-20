package org.cryptobiotic.rlauxe.co.election

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.co.input.MvrComparisonResults
import org.cryptobiotic.rlauxe.co.input.makeMvrComparisons

import org.cryptobiotic.rlauxe.co.auditcenter.CanonicalContest
import org.cryptobiotic.rlauxe.co.auditcenter.ContestProgress
import org.cryptobiotic.rlauxe.co.auditcenter.MvrComparisonLine
import org.cryptobiotic.rlauxe.co.auditcenter.TabulateContest
import org.cryptobiotic.rlauxe.co.auditcenter.TabulateCounty
import org.cryptobiotic.rlauxe.co.input.ContestMergedInfo
import org.cryptobiotic.rlauxe.co.corla.makeCountyStrata
import org.cryptobiotic.rlauxe.co.input.makeMergedInfo
import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.state.CountyManifest
import org.cryptobiotic.rlauxe.co.state.CountyManifestIF
import org.cryptobiotic.rlauxe.co.state.StateManifest
import org.cryptobiotic.rlauxe.strata.Stratum
import java.nio.charset.Charset

val defaultCharset = Charset.forName("ISO-8859-1") // TODO or UTF-8 ? also see Windows-1252
val utf8 = Charset.forName("UTF8") // TODO or UTF-8 ? also see Windows-1252
private val logger = KotlinLogging.logger("ElectionInput")


// used by viewer
val electionInputs = listOf(
    Co2020G(),
    // Statewide2020Redacted(),
    Co2022P(),
    Co2023(),
    Co2024G(),
    Co2025(),
    Co2026G(),
    Co2026P(),
    //Co2026PMerged(),
    //Co2026PwithCvrs(),
)

/*
val statewideIndirections = listOf(
    StatewideIndirection("Statewide2020General"),
    StatewideIndirection("Co2020G"),
    StatewideIndirection("Co2022P"),
    StatewideIndirection("Co2023"),
    StatewideIndirection("Co2024G"),
    StatewideIndirection("Co2025"),
    StatewideIndirection("Co2026P"),
    StatewideIndirection("Statewide2026General"),
)

class StatewideIndirection(val name: String) {
    fun fetch(): ElectionInput? {
        return when (name) {
            "Statewide2020General" -> Statewide2020General()
            "Co2020G" -> Co2020G()
            "Co2022P" -> Co2022P()
            "Co2023" -> Co2023()
            "Co2024G" -> Co2024G()
            "Co2025" -> Co2025()
            "Co2026P" -> Co2026P()
            "Statewide2026General" -> Statewide2026General()
            else -> null
        }
    }
} */

/*
   1. Identify the following 4 files in auditcenter

   1a. generalCanonicalFile is used for the canonical contestName, choiceNames, and counties
        CountyName,ContestName,ContestChoices
        Adams,17th Judicial District Ballot Question 7B,"Yes/For,No/Against"

   1b. tabulateCountyFile has the totals by county
        county_name,contest_name,choice,votes
        Adams,Presidential Electors,Kamala D. Harris / Tim Walz,124050
        Adams,Presidential Electors,Donald J. Trump / JD Vance,103011

   1c. contestRoundFile has the selected contests
        contest_name,audit_reason,random_audit_status,winners_allowed,ballot_card_count,contest_ballot_card_count,winners,min_margin,risk_limit,audited_sample_count,two_vote_over_count,one_vote_over_count,one_vote_under_count,two_vote_under_count,disagreement_count,other_count,gamma,overstatements,optimistic_samples_to_audit,estimated_samples_to_audit
        17th Judicial District Ballot Question 7B,opportunistic_benefits,in_progress,1,516401,279529,"""No/Against""",37549,0.03000000,0,0,0,0,0,0,0,1.03905000,0,101,101
        Adams 12 Five Star Schools Ballot Issue 5D,opportunistic_benefits,in_progress,1,516401,117043,"""No/Against""",12622,0.03000000,0,0,0,0,0,0,0,1.03905000,0,299,299
        Adams 12 Five Star Schools Ballot Issue 5E,opportunistic_benefits,in_progress,1,516401,117043,"""Yes/For""",10481,0.03000000,0,0,0,0,0,0,0,1.03905000,0,360,360

   1d. mvrComparisonFile has the selected mvrs
        county_name,contest_name,imprinted_id,ballot_type,choice_per_voting_computer,audit_board_selection,consensus,record_type,audit_board_comment,timestamp,cvr_id,audit_reason
        Adams,17th Judicial District Ballot Question 7B,101-101-7,52,"""Yes/For""","""Yes/For""",YES,uploaded,"",2024-11-19 09:44:18.62646,178977,
        Adams,17th Judicial District Ballot Question 7B,101-130-14,14,"""Yes/For""","""Yes/For""",YES,uploaded,"",2024-11-19 09:49:44.148182,240137,
        Adams,17th Judicial District Ballot Question 7B,101-146-54,65,"""No/Against""","""No/Against""",YES,uploaded,"",2024-11-19 09:54:41.65526,250284,

   2. use CheckCanonicalNames to cross check names with generalCanonicalFile

   additionally, we may need to make adjustments for cvrExport files, which tend to be divergent.
   subclasses provide contestNameCleanup and candidateNameCleanup
 */

abstract class ElectionInput {
    abstract val seed: String
    abstract val year: String

    abstract val generalCanonicalFile: String
    abstract val tabulateCountyFile: String
    abstract val targetContestsFile: String?
    // abstract val contestSelectionFile: String

    // abstract val mvrComparisonFile: String
    // abstract val resultsReportFile: String?

    abstract fun activityReportFile(round:Int? = null): String?
    abstract fun mvrComparisonFile(round:Int? = null): String
    abstract fun contestProgressFile(round:Int? = null): String
    abstract fun contestSelectionFile(round:Int? = null): String // TODO get rid of
    abstract fun resultsReportFile(round:Int? = null): String?

    fun name() = this.javaClass.simpleName
    fun ncontests() = canonicalContests().size
    fun nuncontested() = canonicalContests().count() { it.value.choices.size < 2 } // TODO < nwinners

    //////////////////////////////////////////////////
    // TODO why do we have two ways of getting the county manifest ??
    // 1) data class StateManifest(val manifests: List<CountyManifest>)
    // data class CountyManifest(val county: String, val batches: List<ManifestBatch>)
    // Find Manifest entries (imprinted_ids) from a PRN, using modulo ncvrs, to match ColoradoRLA PRNG
    // used by MakeStrata

    // 2) corlaCountyInput.readManifestEntries(): ManifestEntries
    // abstracts Dominion and ClearBallot (Garfield 2020, others?)
    // mostly just want the county population

    // both use auditcenter.readCountyManifestCsv

    // abstract fun manifestFile(county: String): String  defer to CountyInput

    open fun statewideManifest() = statewideManifest
    private val statewideManifest: StateManifest by lazy {
        val countyManifests = counties().map { county ->
            val countyInput = corlaCountyInput(county)!!
            val manifestEntries = countyInput.readManifestEntries()
            CountyManifest(county, manifestEntries.manifestBatches)
        }
        StateManifest(countyManifests)
    }
    fun countyManifest(countyName: String): CountyManifestIF? {
        // return statewideManifest().manifests.find { it.county == countyName }
        val countyInput = corlaCountyInput(countyName) ?: return null
        val manifestEntries = countyInput.readManifestEntries()
        return CountyManifest(countyName, manifestEntries.manifestBatches)
    }

    //////////////////////////////////////////////////////
    abstract fun corlaCountyInput(countyName: String): CountyInput? // not null if its a valid county name

    open fun skipCounty(countyName: String) = skipCounties().contains(countyName)
    open fun skipCounties() = listOf("San Juan")

    // in canonical manifest order
    open fun counties(): List<String> {
        val alphaList = canonicalContests().values.map { it.counties }
            .flatten()
            .filter { !skipCounty(it) }
            .toSet()
            .sortedBy{ it.replace(" ", "").lowercase() } // canonical order has the blanks removed
            .toMutableList()
        alphaList.remove("Broomfield")
        alphaList.add("Broomfield")      // add at end
        return alphaList.toList()
    }

    open fun countyPopulation() = countyPopulation // county name to population
    private val countyPopulation: Map<String, Int> by lazy {
        counties().associate { it to countyPopulation(it)  }
    }
    open fun countyPopulation(countyName: String) = corlaCountyInput(countyName)?.countyPopulation() ?: 0

    //////////////////////////////////////
    // data class CanonicalContest(
    //    val contestName: String,
    //    val choices: List<String>
    //    val counties =  mutableSetOf<String>()
    abstract fun canonicalContests(): Map<String, CanonicalContest>
    fun initializeCanonicalContests(): MutableMap<String, CanonicalContest> {
        //val resultOld: List<org.cryptobiotic.rlauxe.co.auditcenter.CanonicalContest> = readGeneralCanonicalList(generalCanonicalFile, this)
        //    .filter { it.counties.any{ !skipCounty(it) } } // keep contests that contain any county that is not skipped

        val result: Map<String, CanonicalContest> = CanonicalContest.readFromFile(generalCanonicalFile, this)
                    .filter { it.value.counties.any{ county -> !skipCounty(county) } } // keep contests that contain any county that is not skipped
        return result.toMutableMap()
    }

    // called by subclasses inside canonicalContests()
    protected fun addCandidates(result: MutableMap<String, CanonicalContest>, contestName: String, addCandidates: List<String>) {
        val current = result[contestName]
        if (current == null) {
            throw RuntimeException("Contest $contestName not found")
        }
        val achoices = current.choices.toList() + addCandidates
        result[contestName] = CanonicalContest(this, current.contestName, choicesIn = achoices).addCounties(current.counties.toList())
    }

    // county -> contest -> TabulateCounty
    open fun countyTabsAllContests(): Map<String, Map<String, TabulateCounty>> = countyTabsAllContests
    private val countyTabsAllContests: Map<String, Map<String, TabulateCounty>> by lazy {
        TabulateCounty.readFromFile(tabulateCountyFile, this )
        // readCountyTabulateCsvFromFile(tabulateCountyFile) // county -> CountyTabAllContests
    }

    // contest -> TabulateContest
    open fun contestTabsAllCounties(): Map<String, TabulateContest> = contestTabsAllCounties
    private val contestTabsAllCounties: Map<String, TabulateContest> by lazy {
        TabulateContest.fromTabulateCounty(countyTabsAllContests()) // make sure you call the subttype function
    }

    open fun contestProgress(): Map<String, ContestProgress> = contestProgress // contestName -> ContestProgress
    private val contestProgress: Map<String, ContestProgress> by lazy {
        ContestProgress.readFromFile(contestProgressFile(null), this ).associateBy { it.contest_name }
    }

    /////////////////////////////////////////////////
    // TODO not converted yet

    // calling sequence is rather delicate ...
    // from the list of mvr, cvr comparisions, we derive the following:
    fun cardComparison(): MvrComparisonResults = cardComparison
    private val cardComparison: MvrComparisonResults by lazy {
        val mvrLines = MvrComparisonLine.readFromFile(mvrComparisonFile())
        makeMvrComparisons(mvrLines.iterator())
    }

    // strata ~= county
    open val countyStrataMap: Map<String, Stratum> by lazy {
        val onlyCounties = cardComparison().countyMvrs.filter { !skipCounty(it.key) }
        makeCountyStrata(this, onlyCounties).associateBy { it.strataName } // countyMvrs are annotated with auditReason
    }

    ///////////////////
    // merge info from all the above, derive the following:

    val mergedContestInfo: Map<String, ContestMergedInfo> by lazy { // contestName -> ContestMergedInfo
        makeMergedInfo(this).associateBy { it.contestName }
    }
    open val contestNc: Map<String, Int> by lazy {  // contestName -> contest Nc
        mergedContestInfo.mapValues { it.value.corlaNc }
    }

    ///////////////////////////////////////////////////////////////////////////////////
    //// needed to match the export contest/candidata names
    fun matchCanonicalContest(county: String, exportContestName: String): CanonicalContest? {
        val cleaned = contestNameCleanup(county, exportContestName)
        val munged = munge(cleaned)
        val result = canonicalContestMungedNames[munged]
        return result
    }

    fun matchCanonicalContest(exportContestName: String): CanonicalContest? {
        val munged = munge(exportContestName)
        return canonicalContestMungedNames[munged]
    }

    fun convertContestName(what: String, otherName: String): String? {
        val cc = matchCanonicalContest(otherName)
        if (cc != null) return cc.contestName
        logger.debug{"Cant find $what: '${otherName}' in canonical file ${generalCanonicalFile}"}
        // matchCanonicalContest("any", from) // wtf any ?
        return null
    }

    // return canonical candidate name
    fun matchCanonicalCandidate(county: String, contest: CanonicalContest, choice: String): String? {
        val cleaned = candidateNameCleanup(county, choice)
        var match = contest.choices.find { munge(it) == munge(cleaned) }
        if (match == null) match = contest.choices.find { it == yesnoCanon(choice) }
        return match
    }

    // return canonical candidate name
    fun matchCanonicalCandidate(county: String, contestName: String, candName: String): String? {
        val canon = matchCanonicalContest(county, contestName)!!  // TODO what?
        return matchCanonicalCandidate(county, canon, candName)
    }

    val canonicalContestMungedNames: Map<String, CanonicalContest> by lazy {
        canonicalContests().mapKeys { munge(it.key) }
    }

    // exportContestName -> canonical name
    // dont use these directly, use matchCanonicalContest() and matchCanonicalCandidate()
    open fun contestNameCleanup(county: String, exportContestName: String) = exportContestName
    open fun candidateNameCleanup(county: String, exportCandidateName: String) = exportCandidateName
}

private val alphnumRE = "[^A-Za-z0-9]".toRegex()
fun munge(name: String): String {
    // var munge = removeParen(name) //  not sure
    val munge = name.replace(alphnumRE, "").lowercase()
    return munge
}

fun yesno(candName:String):String {
    return when (candName.lowercase()) {
        "yes/for" -> "Yes"
        "no/against" -> "No"
        "yes" -> "Yes/For"
        "no" -> "No/Against"
        else -> candName
    }
}
fun yesnoCanon(candName:String):String {
    return when (candName.lowercase()) {
        "for the measure", "yes/for", "yes / for", "yes" -> "Yes"
        "against the measure", "no/against", "no / against", "no" -> "No"
        else -> candName
    }
}

fun isWriteIn(candidateName: String) : Boolean {
    val cleanup = munge(candidateName)
    return cleanup.contains("writein")
}

fun removeParen(name: String): String {
    val pos1 = name.indexOf("(")
    val pos2 = name.indexOf(")")
    if (pos1 > 0 && pos2 > 0) {
        return (name.substring(0, pos1) +
                if (pos2 == name.length-1) "" else name.substring(pos2+1, name.length)).trim()
    }
    return name
}
