package org.cryptobiotic.rlauxe.auditcenter

import org.cryptobiotic.rlauxe.co.auditcenter.ContestProgress
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.input.makeMergedInfo
import org.cryptobiotic.rlauxe.co.election.*
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.trunc
import kotlin.test.Test

class TestReadAuditCenterFiles {
    val input: ElectionInput = Co2020G()

    // @Test
    fun problem() {
        // heres what CountyContestBuilder uses
        val mcontest = input.mergedContestInfo["Presidential Electors"]!!
        // here we git it from input; probably the same
        // no transform of the choices cause they supposed to match hahaha
        val candidateNames: Map<String, Int> = mcontest.choices.mapIndexed { idx, choice -> Pair(choice, idx) }.toMap()
        candidateNames.forEach { println("${trunc(it.key, 40)} -> ${it.value}") }
        println()

        // here we read it from the file
        val contestTabs = input.contestTabsAllCounties()

        val pres = contestTabs["Presidential Electors"]!!
        val ctacChoices = pres.choices.map { Pair(it.key, it.value) }.sortedBy { it.first }.toMap()
        println(pres.contestName)

        val canonical: CanonicalContest = readGeneralCanonicalList(input.generalCanonicalFile, input)
            .find { it.contestName == "Presidential Electors"}!!
        val canonVotes = canonical.choices.sorted()
        canonVotes.forEach {
            val match = ctacChoices[it] != null
            val match2 = candidateNames[it]
            println("${trunc(it, 40)} -> $match $match2")
        }
        println()

        ctacChoices.forEach {
            val match = canonical.matchCanonicalCandidate(it.key)
            val match2 = candidateNames[it.key]?.toString() ?: "HEYA STUPID"
            println("${trunc(it.key, 40)}: ${it.value} -> $match2 : $match")
        }
        println()
    }

    // data class CanonicalContest(
    //    val contestName: String,
    //    val choices: List<String>
    //) {
    //    val counties =  mutableSetOf<String>()
    //  }
    @Test
    fun readGeneralCanonicalList() {
        val canonical = readGeneralCanonicalList(input.generalCanonicalFile, input)
        println("read ${canonical.size} contests from ${input.generalCanonicalFile} (${canonical.sumOf { it.choices.size }} choices)")
        canonical.sortedBy { it.contestName }.forEach { println("  $it") }

        val sizedist = mutableMapOf<Int, Int>() // size, count
        canonical.forEach {
            val count = sizedist.getOrDefault(it.counties.size, 0)
            sizedist[it.counties.size] = count+1
        }
        println("There are ${canonical.size} contests")
        println("There are ${input.canonicalContests().size} canonicalContests")

        println("\nMulticounty contests")
        sizedist.toSortedMap().forEach { println("  ${nfn(it.value, 3)} contests are in ${it.key} counties") }
    }

    //data class CorlaContestRoundCsv(
    //    val contestName: String,
    //    val auditReason: AuditReason,
    //    val nwinners: Int,
    //    val ballotCardCount: Int,
    //    val contestBallotCardCount: Int,
    //    val winners: String,
    //    val minMargin: Int,
    //    val riskLimit: Double,
    //    val gamma: Double,
    //    val optimisticSamplesToAudit: Int,
    //    val estimatedSamplesToAudit: Int,
    //)
    @Test
    fun readColoradoContestRoundFile() {
        // no name cleanup
        val contests = readColoradoContestRoundCsv(input.contestProgressFile())

        // val contests = readColoradoContestRoundCsv(input.contestRoundFile) { contestNameCleanup(it) }
        println("read ${contests.size} contests from ${input.contestProgressFile()}")

        println("\n${trunc("contest", -50)}   Npop,   Nc,   needSamples, auditReason")
        contests.values.forEach {
            print("${trunc(it.contestName, -50)} ")
            print("${nfn(it.ballotCardCount, 7)}, ${
                nfn(
                    it.contestBallotCardCount,
                    7
                )
            },  ${nfn(it.optimisticSamplesToAudit, 7)},")
            println(" ${it.auditReason}")
        }
    }

    //data class CorlaContestRoundCsv(
    //    val contestName: String,
    //    val auditReason: AuditReason,
    //    val nwinners: Int,
    //    val ballotCardCount: Int,
    //    val contestBallotCardCount: Int,
    //    val winners: String,
    //    val minMargin: Int,
    //    val riskLimit: Double,
    //    val gamma: Double,
    //    val optimisticSamplesToAudit: Int,
    //    val estimatedSamplesToAudit: Int,
    //)
    @Test
    fun readContestProgress() {
        // convert to canonical contest name
        val contests = ContestProgress.readFromFile(input.contestProgressFile(), input)
        println("read ${contests.size} contests from ${input.contestProgressFile()}")

        println("\n${trunc("contest", -50)}   Npop,   Nc,   needSamples, auditReason")
        contests.forEach {
            print("${trunc(it.contest_name, -50)} ")
            print("${nfn(it.ballot_card_count, 7)}, ${nfn(it.contest_ballot_card_count, 7)},  ${nfn(it.optimistic_samples_to_audit, 7)},")
            println(" ${it.audit_reason}")
        }
    }

    /* @Test
    fun readCountyTabulateFile() {
        // no name cleanup
        val contests:Map<String, ContestTabAllCounties> = input.contestTabAllCounties
        // val contests = readCountyTabulateCsv(input.tabulateCountyFile, { contestNameCleanup(it)}, { candidateNameCleanup(it) })

        println("read ${contests.size} contests from ${input.tabulateCountyFile} (${contests.values.sumOf { it.choices.size }} choices)")

        println("totalVotesAllCounties")
        contests.values.forEach { contest ->
            val sumCounties = contest.totalCardsInContest
            assertEquals(contest.totalVotesAllCounties, sumCounties)
            println(" ${nfn(contest.totalVotesAllCounties, 7)}, ${contest.contestName}")
        }

        println("\nconvertToCountyContestTabs")
        val cct = convertToCountyTabs(contests.values.toList())
        cct.forEach {
            println(it)
        }
    } */

    @Test
    fun readContestComparison() {
        val (countyMvrs, mvrs, countyStyles) = readContestComparisonCsv(input.mvrComparisonFile())
        // val (contestMvrs, countyMvrs, countyStyles) = readContestComparisonCsv(input.mvrComparisonFile) { contestNameCleanup(it) }
        println("read ${countyStyles.size} counties from ${input.mvrComparisonFile()}; totalStyles=${countyStyles.sumOf { it.styles.size }} totalCards=${ countyStyles.sumOf{it.cardCount} }")

        println("Styles by County")
        countyStyles.forEach {
            println(it.show())
        }

        var countMvrs = 0
        println("\nNmvrs by County")
        println("\ncounty,     county nmvrs")
        countyMvrs.toSortedMap().forEach { (countyName, mvrs) ->
            println("${trunc(countyName, -11)}, ${nfn(mvrs.size, 5)}")
            countMvrs += mvrs.size
        }
        println("total mvrs = $countMvrs")
    }

    // data class ContestMergedInfo(
    //    // canonical
    //    val canonicalContest: CanonicalContest,
    //    val contestName: String,
    //    val choices: List<String>, // canonical choice names
    //    val counties: Set<String>,
    //    val voteForN: Int,  // winners_allowed
    //    val marginInVotes: Int, // min_margin
    //    val riskLimit: Double, // risk_limit
    //
    //    /// CORLA
    //    val corlaReason: AuditReason,
    //    val corlaPop:Int,        // ballot_card_count = corla population
    //    val corlaNc:Int,         // contest_ballot_card_count
    //    val corlaEstSamples: Int,  // uses margin = marginInVotes / corlaPop
    //
    //    // rlauxe style based
    //    val rlauxeEstSamples: Int,  // uses margin = marginInVotes / corlaNc
    //)

    // data class MergedContestInfo(
    //    // canonical
    //    val contestName: String,
    //    val choices: List<String>,
    //    val counties: Set<String>,
    //
    //    // contestRound
    //    val auditReason: AuditReason,
    //    val npop:Int,
    //    val nc:Int,
    //    val voteForN: Int,
    //    val nsamples: Int,
    //    val marginInVotes: Int,
    //
    //    // mvr file
    //    val countyMvrs: Int,
    //    val statewideMvrs: Int,
    //)
    //
    //data class StrataInfo(
    //    val strataName: String, // county or canonical contest name
    //    val countyMvrs: Int, // the number of mvrs drawn in the county sampling
    //    val stateMvrs: Int, // the number of mvrs drawn from the state sampling that are in the county or in one of the contest's counties ??
    //    val population: Int,  // round.ballot_card_count == population
    //)
    //
    //data class MergedInfo(
    //    val mergedContestInfo: List<ContestMergedInfo>,
    //    val countyStrata: Map<String, StrataInfo>,
    //)
    @Test
    fun showMergeContestInfo() {
        val mergedContestInfo = makeMergedInfo(Co2020G())

        println("\nMerged Contest Info")
        println("\n${trunc("contest", -50)} corlaPop, corlaNc, voteMargin, countyMvrs, stateMvrs, Ncounties, corlaReason")
        mergedContestInfo.forEach {
            print("${trunc(it.contestName, -50)} ")
            print(" ${nfn(it.corlaPop, 7)}, ${nfn(it.corlaNc, 7)},   ${nfn(it.marginInVotes, 7)},")
            print("    ${nfn(it.stratum!!.countyMvrs, 7)},  ${nfn(it.stratum!!.stateMvrs, 7)}, ")
            println("        ${nfn(it.counties.size, 3)},   ${it.corlaReason}")
        }
        println()
    }

}