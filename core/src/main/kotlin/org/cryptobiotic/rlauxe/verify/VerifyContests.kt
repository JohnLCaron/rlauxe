package org.cryptobiotic.rlauxe.verify

import com.github.michaelbull.result.unwrap
import com.github.michaelbull.result.unwrapError
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.irv.RaireAssorter
import org.cryptobiotic.rlauxe.util.CloseableIterable
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.margin2mean
import org.cryptobiotic.rlauxe.util.mean2margin
import org.cryptobiotic.rlauxe.util.pfn
import org.cryptobiotic.rlauxe.util.tabulateOneAuditPools
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.util.sumContestTabulations
import org.cryptobiotic.rlauxe.workflow.PersistedAuditManager
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.forEach
import kotlin.text.appendLine
import kotlin.use

//// obsolete
// pre audit verification; no access to mvrs.
// for all audit types. Cards and CardPools must already be published, contests might not,
// but only if you call verify with the contests. note only then do you get contestUA.preAuditStatus saved
class VerifyContests(val auditRecordLocation: String, val show: Boolean = false) { // val auditRecord: AuditRecord
    val config: Config
    val allContests: List<ContestWithAssertions>?
    val allInfos: Map<Int, ContestInfo>?
    val sortedManifest: SortedManifest
    val cardPools: List<CardPoolIF>?

    init {
        val result = AuditRecord.readWithResult(auditRecordLocation)
        val auditRecord = if (result.isOk) result.unwrap() else {
            println(result.unwrapError())
            throw RuntimeException(result.unwrapError().toString())
        }
        config = auditRecord.config
        allContests = auditRecord.contests.sortedBy { it.id }
        allInfos = allContests.map{ it.contest.info() }.associateBy { it.id }

        val mvrManager = PersistedAuditManager(auditRecord)

        sortedManifest = mvrManager.sortedManifest()
        cardPools = mvrManager.pools()
    }

    fun verify() = verify( allContests!!, show = show)

    fun verifyContest(contest: ContestWithAssertions) = verify(listOf(contest), show = true)

    fun verify(contests: List<ContestWithAssertions>, show: Boolean): VerifyResults {
        val results = VerifyResults()
        results.addMessage("---RunVerifyContests on $auditRecordLocation")
        if (contests.size == 1) results.addMessage("  ${contests.first()} ")

        // all
        val infos = allInfos ?: contests.associate { it.id to it.contest.info() }
        preAuditContestCheck(contests, config.sampling, results)
        println("preAuditContestCheck done")
        val contestSummary = verifyManifest(config, contests, sortedManifest.cardIterable, infos, results)
        println("verifyManifest done")

        // OA
        if (config.isOA) {
            if (cardPools != null) {
                verifyOAagainstCards(contests, contestSummary, cardPools, infos, results, show = show)
                verifyOAassortAvg(contests, sortedManifest.cardIterable.iterator(), results, show = show)
                verifyOApools(contests, contestSummary, cardPools, results, show = show)
            }
        }

        // CLCA
        if (config.isClca) {
            verifyClcaAgainstCards(contests, contestSummary, results, show = show)
            println("verifyClcaAgainstCards done")

            verifyClcaAssortAvg(contests, sortedManifest.cardIterable.iterator(), results, show = show)
            println("verifyClcaAssortAvg done")

        }
        return results
    }
}

data class ContestSummary(
    val allVotes: Map<Int, ContestTabulation>,
    val nonpooled: Map<Int, ContestTabulation>,
    val pooled: Map<Int, ContestTabulation>,
    val totalCards: Int
)

private val showProgress = false

// all auditTypes, including polling
fun verifyManifest(
    config: Config,
    contestsUA: List<ContestWithAssertions>,
    sortedManifest: CloseableIterable<AuditableCard>,
    infos: Map<Int, ContestInfo>,
    results: VerifyResults,
): ContestSummary {
    results.addMessage("VerifyManifest")

    val allCvrVotes = mutableMapOf<Int, ContestTabulation>()
    val nonpooled = mutableMapOf<Int, ContestTabulation>()
    val pooled = mutableMapOf<Int, ContestTabulation>()

    val countyIds = mutableSetOf<String>()
    val indexSet = mutableSetOf<Int>()
    val indexList = mutableListOf<Pair<Int, Long>>()

    var countDuplicateIds = 0
    var countDuplicateIdxs = 0
    var countDisorderPrns = 0
    var count = 0
    var lastCard: AuditableCard? = null
    sortedManifest.iterator().use { cardIter ->
        while (cardIter.hasNext()) {
            val card = cardIter.next()
            // 1. Check that all card locations and indices are unique, and the card prns are in ascending order
            val countyId = "${card.county}:${card.id()}"
            if (!countyIds.add(countyId)) {
                if (countDuplicateIds < 10) results.addError("$count duplicate card.id ${countyId}")
                countDuplicateIds++
            }

            if (!indexSet.add(card.index())) {
                if (countDuplicateIdxs < 10) results.addError("$count duplicate card.index ${card.index()}")
                countDuplicateIdxs++
            }

            if (lastCard != null) {
                if (card.prn() <= lastCard.prn()) {
                    if (countDisorderPrns < 10) results.addError("$count prn out of order lastCard = $lastCard card = ${card}")
                    countDisorderPrns++
                }
            }

            indexList.add(Pair(card.index(), card.prn()))
            lastCard = card
            count++

            // while we are iterating through the cards, might as well do contest tabulation
            infos.forEach { (contestId, info) ->
                val allTab = allCvrVotes.getOrPut(contestId) { ContestTabulation(info) }
                if (card.hasContest(contestId)) { // TODO heres a possible problem, believing possibleContests() ??
                    if (card.votes(contestId) != null) {
                        val cands = card.votes(contestId)!!
                        allTab.addVotes(cands, card.phantom())
                    } else {
                        if (card.phantom()) allTab.nphantoms++
                        allTab.ncardsTabulated++
                    }

                    if (card.poolId() == null) {
                        val nonpoolTab = nonpooled.getOrPut(contestId) { ContestTabulation(infos[contestId]!!) }
                        if (card.votes(contestId) != null) {
                            val cands = card.votes(contestId)!!
                                nonpoolTab.addVotes(cands, card.phantom())  // for IRV
                        } else {
                            if (card.phantom()) nonpoolTab.nphantoms++
                            nonpoolTab.ncardsTabulated++
                        }
                    } else {
                        val poolTab = pooled.getOrPut(contestId) { ContestTabulation(infos[contestId]!!) }
                        poolTab.ncardsTabulated++
                    }
                }
            }

            if (showProgress) {
                if (count % 1000 == 0) print("$count, ")
                if (count % 10000 == 0) println()
                if (count % 100000 == 0) println()
            }
        }
    }
    // 1. Check that all card locations and indices are unique, and the card prns are in ascending order
    if (!results.hasErrors) {
        results.addMessage("  verified that $count cards in the Manifest are ordered with no duplicate locations or indices")
    } else {
        results.addMessage("  $count cards in the sortedManifest have $countDuplicateIds duplicateIds; $countDuplicateIdxs; duplicateIndex $countDisorderPrns out of order prns")
    }
    println("verifyManifest count sortedManifest $count")

    // 2. Given the seed and the PRNG, check that the PRNs are correct and are assigned sequentially by index.
    var countPrnErrs = 0
    val indexSorted = indexList.sortedBy { it.first }
    val prng = config.createPrng()
    indexSorted.forEachIndexed { idx, it ->
        val prn = prng.next()
        if (it.second != prn)
            countPrnErrs++
    }
    if (countPrnErrs > 0)
        results.addError("  $count cards in the Manifest do not have correct prn: there are $countPrnErrs errors")
    else
      results.addMessage("  verified that $count cards in the Manifest have correct prn")
    println("verifyManifest countPrnErrs: $countPrnErrs")

    // 3. check if card tabulation agrees with contest population count
    var countPopErrs = 0
    contestsUA.forEach {
        val tab = allCvrVotes[it.id]!!
        if (tab.ncardsTabulated != it.Npop) {
            results.addError("contest ${it.id} Npop ${it.Npop} disagree with cards = ${tab.ncardsTabulated}")
            countPopErrs++
        }
    }
    println("verifyManifest3 count ncardsTabulated != it.Npop: $countPopErrs ")

    // 4. Check that the count of phantom cards containing a contest = Contest.Nc - Contest.Ncast.
    // 5. Check that the count of non-phantom cards containing a contest = Contest.Ncast.
    var phantomErrs = 0
    if (config.isClca) {
        var allOk = true
        contestsUA.forEach { contestUA ->
            val contestTab = allCvrVotes[contestUA.id]
            if (contestTab == null) {
                results.addError("contest ${contestUA.id} not found in tabulated cards")
                allOk = false

            } else {
                // 4. check that the count of phantom cards containing a contest = Contest.Nc - Contest.Ncast.
                if (contestUA.Nc - contestUA.contest.Ncast() != contestTab.nphantoms) {
                    results.addError("contest ${contestUA.id} Nphantoms ${contestUA.Nphantoms} disagree with cards = ${contestTab.nphantoms}")
                    contestUA.preAuditStatus = TestH0Status.ContestMisformed
                    allOk = false
                    phantomErrs++
                }
                // 5. Check that the count of non-phantom cards containing a contest = Contest.Ncast.
                if (contestUA.contest.Ncast() != contestTab.ncards() - contestTab.nphantoms) {
                    results.addError("contest ${contestUA.id} Ncast ${contestUA.contest.Ncast()} disagree with non-phantom cards = ${contestTab.ncards() - contestTab.nphantoms}")
                    contestUA.preAuditStatus = TestH0Status.ContestMisformed
                    allOk = false
                    phantomErrs++
                }
            }
        }
        if (allOk) results.addMessage("  verified that contest.Nc and Np agree with manifest")
        println("verifyManifest coun phantomErrs = $phantomErrs")

    }
    return ContestSummary(allCvrVotes, nonpooled, pooled, count)
}

fun verifyClcaAssortAvg(
    contestsUA: List<ContestWithAssertions>,
    cards: CloseableIterator<AuditableCard>,
    result: VerifyResults,
    show: Boolean = false
): VerifyResults {
    result.addMessage("verifyClcaAssortAvg")

    var allOk = true

    // sum all the assorter values in one pass across all the cvrs, including Pools
    val cardAssortAvgs = mutableMapOf<Int, MutableMap<String, AssortAvg>>()  // contest -> assorter -> AssortAvg

    cards.use { cardIter ->
        while (cardIter.hasNext()) {
            val card = cardIter.next()
            contestsUA.forEach { contestUA ->
                if (card.hasContest(contestUA.id)) {
                    val assorters = cardAssortAvgs.getOrPut(contestUA.id) { mutableMapOf() }
                    contestUA.clcaAssertions.forEach { cassertion ->
                        val passorter = cassertion.assorter
                        val assortAvg = assorters.getOrPut(passorter.hashcodeDesc()) { AssortAvg() }
                        assortAvg.ncards++
                        assortAvg.totalAssort += passorter.assort(card, usePhantoms = false)
                    }
                }
            }
        }
    }

    // 3. For each contest and each assorter, check that its diluted margin agrees with the average assort value across all contests.
    contestsUA.forEach { contestUA ->
        val cardAssortAvg = cardAssortAvgs[contestUA.id]
        if (cardAssortAvg == null)
            print("")
        contestUA.assertions.forEach { assertion ->
            val passorter = assertion.assorter
            val assortAvg = cardAssortAvg!![passorter.hashcodeDesc()]!!
            val margin = passorter.dilutedMargin()
            if (!doubleIsClose(margin, assortAvg.margin())) {
                result.addError("  verifyClcaAssortAvg margin does not agree for contest ${contestUA.id} assorter='$passorter'")
                result.addError("     margin= ${pfn(margin)} cvrs.assortMargin= ${pfn(assortAvg.margin())} ncards=${assortAvg.ncards}")
                contestUA.preAuditStatus = TestH0Status.ContestMisformed
                allOk = false
            } else {
                if (show) result.addMessage("  dilutedMargin agrees with cvrs.assortMargin= ${pfn(assortAvg.margin())} for contest ${contestUA.id} assorter='$passorter'")
            }
        }
    }
    result.addMessage("  verifyClcaAssortAvg allOk = $allOk")
    return result
}


// calculate diluted margin from assort values and poolAverages
fun verifyOAassortAvg(
    contestsUA: List<ContestWithAssertions>,
    cards: CloseableIterator<AuditableCard>,
    result: VerifyResults,
    show: Boolean = false
): VerifyResults {
    result.addMessage("verifyOAassortAvg")

    var allOk = true

    // sum all the assorter values in one pass across all the cards, using PoolAverage when card is in a pool
    val cardAssortAvgs = mutableMapOf<Int, MutableMap<String, AssortAvg>>()  // contest -> assorter -> average
    cards.use { cardIter ->
        while (cardIter.hasNext()) {
            val card = cardIter.next()

            contestsUA.forEach { contestUA ->
                val avg = cardAssortAvgs.getOrPut(contestUA.id) { mutableMapOf() }
                contestUA.clcaAssertions.forEach { cassertion ->
                    if (cassertion.cassorter is OneAuditClcaAssorter) { //  may be Raire
                        val oaCassorter = cassertion.cassorter
                        val passorter = oaCassorter.assorter
                        val assortAvg = avg.getOrPut(passorter.hashcodeDesc()) { AssortAvg() }
                        if (card.hasContest(contestUA.id)) { // TODO this is not diluted ??
                            val assortVal = if (card.poolId() != null)
                                oaCassorter.poolAverages.assortAverage[card.poolId()!!]!!
                            else
                                passorter.assort(card, usePhantoms = false) // TODO what about missing ??
                            assortAvg.totalAssort += assortVal
                            assortAvg.ncards++
                        }
                    }
                }
            }
        }
    }

    // compare the assortAverage with the margin in passorter.
    contestsUA.forEach { contestUA ->
        val cardAssortAvg = cardAssortAvgs[contestUA.id]
        if (cardAssortAvg == null) {
            print("${contestUA.id}")
            throw RuntimeException()
        }
        contestUA.clcaAssertions.forEach { cassertion ->
            val cassorter = cassertion.cassorter
            val passorter = cassertion.assorter
            if (cardAssortAvg[passorter.hashcodeDesc()] != null) {  //  may be Raire
                val assortAvg = cardAssortAvg[passorter.hashcodeDesc()]!!
                val margin = cassorter.assorterMargin
                if (!doubleIsClose(margin, assortAvg.margin())) {
                    result.addError("  verifyOAassortAvg margin does not agree for contest ${contestUA.id} assorter '$passorter'")
                    result.addError("     margin= ${pfn(margin)} cvrs.assortMargin= ${pfn(assortAvg.margin())} ncards=${assortAvg.ncards} Npop=${contestUA.Npop}")
                    contestUA.preAuditStatus = TestH0Status.ContestMisformed
                    allOk = false
                } else {
                    if (show) result.addMessage("  dilutedMargin agrees with cvrs.assortMargin= ${pfn(assortAvg.margin())} for contest ${contestUA.id} assorter '$passorter'")
                }
            }
        }
    }
    result.addMessage("  verifyOAassortAvg allOk = $allOk")
    return result
}

///////////////////////////////////////////////////////////////////////
// above obsolete, below is still used

// TODO use ErrorMessages? here we have both messages and errors
class VerifyResults() {
    val messes = mutableListOf<String>()
    var hasErrors = false

    constructor(error: String): this() {
        addError(error)
    }

    fun addMessage(mess: String) = messes.add(mess)
    fun addError(mess: String) {
        addMessage(" *** $mess")
        hasErrors = true
        println(mess)
    }

    override fun toString() = buildString {
        messes.forEach { appendLine(it) }
    }
}

fun verifyClcaAgainstCards(
    contests: List<ContestWithAssertions>,
    contestSummary: ContestSummary,
    result: VerifyResults,
    show: Boolean = false
) {
    result.addMessage("verifyClcaAgainstCards")

    val allCvrVotes = contestSummary.allVotes

    // 1. CLCA: Check that card tabulation agrees with each contest's votes.
    var allOk = true
    contests.filter { it.preAuditStatus == TestH0Status.InProgress && !it.isIrv }.forEach { contestUA ->
        val contestVotes = contestUA.contest.votes()!!
        val cvrTab = allCvrVotes[contestUA.id]
        if (cvrTab == null) {
            result.addError("contest ${contestUA.id} not found in tabulated Cvrs")
            allOk = false
        } else {
            if (!checkEquivilentVotes(contestVotes, cvrTab.votes)) {
                result.addError("contest ${contestUA.id} votes disagree with cvrs")
                result.addError("    contestVotes = $contestVotes")
                result.addError("          cvrTab = ${cvrTab.votes}")
                contestUA.preAuditStatus = TestH0Status.ContestMisformed
                allOk = false
            } else {
                if (show) result.addMessage("  contest ${contestUA.id} contest.votes matches cvrTabulation")
            }
        }
    }
    result.addMessage("  verifyCvrs allOk = $allOk")
}

fun verifyOAagainstCards(
    contests: List<ContestWithAssertions>,
    //     val allVotes: Map<Int, ContestTabulation>,
    //    val nonpooled: Map<Int, ContestTabulation>,
    //    val pooled: Map<Int, ContestTabulation>,
    contestSummary: ContestSummary,
    cardPools: List<CardPoolIF>,
    infos: Map<Int, ContestInfo>,
    result: VerifyResults,
    show: Boolean = false
) {
    val poolSums = tabulateOneAuditPools(cardPools, infos)
    // pooled + nonpooled = nPop
    // sumWithPools = nonpooled + poolSums = Nc
    val sumWithPools = mutableMapOf<Int, ContestTabulation>()
    sumWithPools.sumContestTabulations(contestSummary.nonpooled)
    sumWithPools.sumContestTabulations(poolSums)

    result.addMessage("verifyOAagainstCards")
    if (show) {
        contests.forEach { contest ->
            val id = contest.id
            result.addMessage("  contest ${id}")
            result.addMessage("               all = ${contestSummary.allVotes[id]}")
            result.addMessage("         nonpooled = ${contestSummary.nonpooled[id]}")
            result.addMessage("            pooled = ${contestSummary.pooled[id]}")
            result.addMessage("          poolSums = ${poolSums[id]}")
            result.addMessage("          sumWithPools = ${sumWithPools[id]}")
        }
    }


    // 2. OneAudit: Check that card tabulation plus pool subtotals agree with each contest's votes
    var allOk = true
    contests.filter { it.preAuditStatus == TestH0Status.InProgress && !it.isIrv }.forEach { contestUA ->
        val contestVotes = contestUA.contest.votes()!!
        val sumWithPool = sumWithPools[contestUA.id]
        if (sumWithPool == null) {
            result.addError("contest ${contestUA.id} not found in tabulated Cvrs")
            allOk = false
        } else {
            if (!checkEquivilentVotes(contestVotes, sumWithPool.votes)) {
                result.addError("contest ${contestUA.id} votes disagree with sumWithPool = $sumWithPool")
                result.addError("    contestVotes = ${contestVotes.toSortedMap()}")
                result.addError("    sumWithPools = ${sumWithPool.votes.toSortedMap()}")
                result.addError("    allVotes = ${contestSummary.allVotes[contestUA.id]!!.votes.toSortedMap()}")
                result.addError("    cvrVotes = ${contestSummary.nonpooled[contestUA.id]!!.votes.toSortedMap()}")
                result.addError("    poolVotes = ${contestSummary.pooled[contestUA.id]?.votes?.toSortedMap()}")
                contestUA.preAuditStatus = TestH0Status.ContestMisformed
                allOk = false
            } else {
                if (show) result.addMessage("  contest ${contestUA.id} contest.votes matches sumWithPool")
            }
        }
    }
    result.addMessage("  verifyCvrs allOk = $allOk")
}

// verify assorter diluted margin from cvrs and cardPools
fun verifyOApools(
    contestsUA: List<ContestWithAssertions>,
    contestSummary: ContestSummary,
    cardPools: List<CardPoolIF>,
    result: VerifyResults,
    show: Boolean = false
): VerifyResults {
    result.addMessage("verifyOApools")
    var allOk = true

    val cvrTabs = contestSummary.nonpooled

    contestsUA.forEach { contestUA ->
        val contestId = contestUA.id

        // the cvrs
        contestUA.clcaAssertions.forEach { cassertion ->
            val cassorter = cassertion.cassorter as OneAuditClcaAssorter
            val passorter = cassertion.assorter
            val assortAvg = AssortAvg()

            // the cvrs
            val cvrTab = cvrTabs[contestId]
            if (cvrTab != null) {
                val cvrMargin = if (contestUA.isIrv) {
                    val rassorter = passorter as RaireAssorter
                    val cvrVotes = cvrTab.irvVotes.makeVotes(contestUA.ncandidates)
                    rassorter.calcMarginFromVotes(cvrVotes, cvrTab.ncardsTabulated)
                } else {
                    passorter.calcMarginFromRegVotes(cvrTab.votes, cvrTab.ncardsTabulated)
                }
                val cvrMean = margin2mean(cvrMargin)
                assortAvg.ncards += cvrTab.ncardsTabulated
                assortAvg.totalAssort += cvrTab.ncardsTabulated * cvrMean
            }

            // the pools
            cardPools.forEach { pool ->
                val poolAvg = cassorter.poolAverages.assortAverage[pool.countyId()]
                if (poolAvg != null) {
                    assortAvg.totalAssort += poolAvg * pool.ncards()
                    assortAvg.ncards += pool.ncards()
                }
            }

            // 5. OneAudit: check that the OneAudit assorters contain the correct poolAverage for each pool that has the corresponding contest.
            val margin = cassorter.assorterMargin
            if (!doubleIsClose(margin, assortAvg.margin())) {
                result.addError("  verifyOApools margin does not agree for contest ${contestUA.id} cassorter '$cassorter")
                result.addError("     margin= ${pfn(margin)} cardPools assortMargin= ${pfn(assortAvg.margin())} ncards=${assortAvg.ncards} Npop=${contestUA.Npop}")

                contestUA.preAuditStatus = TestH0Status.ContestMisformed
                allOk = false
            } else {
                if (show) result.addMessage("  dilutedMargin agrees with cvrs.assortMargin= ${pfn(assortAvg.margin())} for contest ${contestUA.id} cassorter '$cassorter'")
            }
        }
    }
    result.addMessage("  verifyOApools allOk = $allOk")
    return result
}

// ok if one has zero votes and the other doesnt
fun checkEquivilentVotes(votes1: Map<Int, Int>, votes2: Map<Int, Int>, ) : Boolean {
    if (votes1 == votes2) return true
    val votes1z = votes1.filter{ (_, vote) -> vote != 0 }
    val votes2z = votes2.filter{ (_, vote) -> vote != 0 }
    return votes1z == votes2z
}

// for calculating average from running total, see addOAClcaAssorters
class AssortAvg() {
    var ncards = 0
    var totalAssort = 0.0
    fun avg() : Double = if (ncards == 0) 0.0 else totalAssort / ncards
    fun margin() : Double = mean2margin(avg())

    override fun toString(): String {
        return "AssortAvg(ncards=$ncards, totalAssort=$totalAssort avg=${avg()} margin=${margin()})"
    }
}