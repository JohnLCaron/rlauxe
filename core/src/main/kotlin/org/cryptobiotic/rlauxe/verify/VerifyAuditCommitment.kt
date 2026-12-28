package org.cryptobiotic.rlauxe.verify

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import com.github.michaelbull.result.unwrapError
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.ErrorMessages
import org.cryptobiotic.rlauxe.util.Prng
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.pfn
import org.cryptobiotic.rlauxe.util.sumContestTabulations
import org.cryptobiotic.rlauxe.workflow.PersistedAuditManager

class VerifyAuditCommitment(val topdir: String, contestId: Int? = null, show: Boolean = false) {
    val audit: AuditCommitment
    val auditType: AuditType
    val contests: List<ContestWithAssertions>
    val infos: Map<Int, ContestInfo>
    val batchSet: Set<StyleIF>

    init {
        val result = readAuditCommitment(topdir)
        audit = if (result.isOk) result.unwrap() else {
            println(result.unwrapError())
            throw RuntimeException(result.unwrapError().toString())
        }

        auditType = audit.electionInfo.auditType
        contests = audit.contests
        infos = contests.map{ it.contest.info() }.associateBy { it.id }
        val useBatches = audit.styles ?: audit.pools
        batchSet = useBatches?.toSet() ?: emptySet()
    }

    fun verify(): VerifyResults {
        val results = VerifyResults()
        results.addMessage("---VerifyElection on $topdir")
        if (contests.size == 1) results.addMessage("  ${contests.first()} ")

        // the whole point of visitors is to only run through the cards once
        val visitors = mutableListOf <(AuditableCard, Int) -> Unit>()

        val verify = VerifySortedCardManifest(auditType, contests, infos, batchSet, audit.auditCreationConfig.createPrng(), results)
        visitors.add(verify.visitor)

        val verifyVisitor = if (auditType.isOA()) {
            val verifyOAassort = VerifyOAassortAvg(contests)
            visitors.add(verifyOAassort.visitor)
            verifyOAassort
        } else {
            val verifyClcaAssort = VerifyClcaAssortAvg(contests)
            visitors.add(verifyClcaAssort.visitor)
            verifyClcaAssort
        }

        // only iterate through the cards once
        val contestSummary = iterateSortedCardManifest(audit.sortedManifest, infos, results) { card, count ->
            visitors.forEach { it.invoke(card, count) }
        }

        verify.check(contestSummary)

        // CLCA
        if (auditType.isClca()) {
            verifyClcaAgainstCards(contests, contestSummary, results)
            verifyVisitor.check(contestSummary)
        }

        // OA
        if (auditType.isOA()) {
            verifyOAagainstCards(contests, contestSummary, audit.pools!!, infos, results)
            verifyOApools(contests, contestSummary, audit.pools, results)
            verifyVisitor.check(contestSummary)
        }

        return results
    }

    fun iterateSortedCardManifest(
        cards: CloseableIterator<AuditableCard>,
        infos: Map<Int, ContestInfo>,
        results: VerifyResults,
        visits: (AuditableCard, Int) -> Unit,
    ): ContestSummary {
        results.addMessage("iterateSortedCardManifest")

        val cvrTabs = mutableMapOf<Int, ContestTabulation>()
        infos.forEach { (contestId, info) ->
            cvrTabs[contestId] = ContestTabulation(info)
        }
        val poolTabs = mutableMapOf<Int, ContestTabulation>()

        var count = 0
        cards.use { cardIter ->
            while (cardIter.hasNext()) {
                val card = cardIter.next()
                visits(card, count)
                val style = card.style

                if (!style.isPool()) {
                    style.possibleContests().forEach { contestId -> // TODO or use possibleContests()
                        val cvrTab = cvrTabs[contestId]!!
                        if (card.votes(contestId) != null) {
                            val cands = card.votes(contestId)!!
                            cvrTab.addVotes(cands, card.phantom)
                        }
                    }
                } else {
                    style.possibleContests().forEach { contestId ->
                        val poolTab = poolTabs.getOrPut(contestId) { ContestTabulation(infos[contestId]!!) }
                        poolTab.ncardsTabulated++
                    }
                }
                count++
                if (count % 10000 == 0) print("$count, ")
                if (count % 100000 == 0) println()
            }
        }
        if (!results.hasErrors) {
            results.addMessage("  read all cards")
        }

        // maybe not needed anymore ??
        val sumTabs = mutableMapOf<Int, ContestTabulation>()
        sumTabs.sumContestTabulations(cvrTabs)
        sumTabs.sumContestTabulations(poolTabs)

        return ContestSummary(sumTabs, cvrTabs, poolTabs, count)
    }

}



data class AuditCommitment(val electionInfo: ElectionInfo, val auditCreationConfig: AuditCreationConfig,
                           val contests: List<ContestWithAssertions>, val styles: List<StyleIF>?,
                           val pools: List<CardPoolIF>?,
                           val sortedManifest: CloseableIterator<AuditableCard> )

fun readAuditCommitment(topdir: String): Result<AuditCommitment, ErrorMessages> {
    val errs = ErrorMessages("readElectionRecord from '${topdir}'")

    val auditRecord = AuditRecord.read(topdir) as AuditRecord
    val mvrManager = PersistedAuditManager(auditRecord)

    val electionInfo = auditRecord.electionInfo
    val config = auditRecord.config
    val contests = auditRecord.contests
    val styles = mvrManager.styles()
    val pools = mvrManager.pools()
    val sortedManifest = mvrManager.sortedManifest()

    return if (errs.hasErrors()) Err(errs) else
        Ok(AuditCommitment(electionInfo, config.creation, contests, styles, pools, sortedManifest.cardIterable.iterator()))
}

interface VerifyVisitor {
    val result: VerifyResults
    val visitor: (AuditableCard, Int) -> Unit
    fun check(summary: ContestSummary)
}

class VerifySortedCardManifest(
    val auditType: AuditType,
    val contestsUA: List<ContestWithAssertions>,
    val infos: Map<Int, ContestInfo>,
    val batchSet: Set<StyleIF>,
    val prng: Prng,
    resultsIn: VerifyResults,
): VerifyVisitor {
    override val result: VerifyResults = resultsIn

    val allCvrVotes = mutableMapOf<Int, ContestTabulation>()
    val nonpooled = mutableMapOf<Int, ContestTabulation>()
    val pooled = mutableMapOf<Int, ContestTabulation>()

    val countyIdSet = mutableSetOf<String>()
    val indexSet = mutableSetOf<Int>()
    val indexList = mutableListOf<Pair<Int, Long>>()

    var count = 0
    var lastCard: AuditableCard? = null

    init {
        result.addMessage("verifySortedCardManifest")
    }

    override val visitor: (AuditableCard, Int) -> Unit = { card, count ->

        // all card id and indices are unique
        val countyId = "${card.county}:${card.id()}"
        if (!countyIdSet.add(countyId)) {
            result.addError("$count duplicate card county:id ${countyId}")
        }
        if (!indexSet.add(card.index())) {
            result.addError("$count duplicate card.index ${card.index()}")
        }

        // card prns are in ascending order
        if (lastCard != null) {
            if (card.prn() <= lastCard!!.prn()) {
                result.addError("$count prn out of order lastCard = $lastCard card = ${card}")
            }
        }
        lastCard = card

        indexList.add(Pair(card.index(), card.prn()))

        // check that batch exists
        if (!CardStyle.useVotes(card.styleId) && !batchSet.contains(card.style)) {
            result.addError("card $count ${card.id()} batch ${card.style} not in batches")
        }

        infos.forEach { (contestId, info) ->
            val allTab = allCvrVotes.getOrPut(contestId) { ContestTabulation(info) }
            if (card.hasContest(contestId)) {
                if (card.votes(contestId) != null) { // happens when cardStyle == all
                    val cands = card.votes(contestId)!!
                    allTab.addVotes(cands, card.phantom())
                } else {
                    if (card.phantom()) allTab.nphantoms++
                    allTab.ncardsTabulated++
                }

                if (card.poolId() == null) {
                    val nonpoolTab = nonpooled.getOrPut(contestId) { ContestTabulation(infos[contestId]!!) }
                    if (card.votes(contestId) != null) { // happens when cardStyle == all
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
    }

    override fun check(summary: ContestSummary) {

        //     if (!results.hasErrors) {
        //    results.addMessage("  verified that $count cards in the Manifest are ordered with no duplicate locations or indices")
        //}

        // Given the seed and the PRNG, check that the PRNs are correct and are assigned sequentially by index.
        var countErrs = 0
        val indexSorted = indexList.sortedBy { it.first }
        indexSorted.forEachIndexed { idx, it ->
            val prn = prng.next()
            if (it.second != prn)
                countErrs++
        }
        if (countErrs > 0)
            result.addError("  $count cards in the Manifest do not have correct prn: there are $countErrs errors")
        else
            result.addMessage("  verified that $count cards in the Manifest have correct prn")

        // check if tabulation agrees with diluted count
        contestsUA.forEach {
            val tab = allCvrVotes[it.id]!!
            if (tab.ncardsTabulated != it.Npop) {
                result.addError("contest ${it.id} Npop ${it.Npop} disagree with cards = ${tab.ncardsTabulated}")
            }
        }

        // 3. If hasStyle, check that the count of phantom cards containing a contest = Contest.Nc - Contest.Ncast.
        // 4. If hasStyle, check that the count of non-phantom cards containing a contest = Contest.Ncast.
        if (auditType.isClca()) {
            var allOk = true
            contestsUA.forEach { contestUA ->
                val contestTab = allCvrVotes[contestUA.id]
                if (contestTab == null) {
                    result.addError("contest ${contestUA.id} not found in tabulated cards")
                    allOk = false

                } else {
                    // 4. check that the count of phantom cards containing a contest = Contest.Nc - Contest.Ncast.
                    if (contestUA.Nphantoms != contestTab.nphantoms) {
                        result.addError("contest ${contestUA.id} Nphantoms ${contestUA.Nphantoms} disagree with cards = ${contestTab.nphantoms}")
                        contestUA.preAuditStatus = TestH0Status.ContestMisformed
                        allOk = false
                    }
                }
            }
            if (allOk) result.addMessage("  verified that contest.Nc and Np agree with manifest")
        }
    }
}

class VerifyClcaAssortAvg(
    val contestsUA: List<ContestWithAssertions>,
    val show: Boolean = false
): VerifyVisitor {
    override val result = VerifyResults("verifyClcaAssortAvg")
    var allOk = true
    // sum all the assorter values in one pass across all the cvrs, including Pools
    val cardAssortAvgs = mutableMapOf<Int, MutableMap<String, AssortAvg>>()  // contest -> assorter -> AssortAvg
    val contestUAs = contestsUA.associateBy { it.id }

    override val visitor: (AuditableCard, Int) -> Unit = { card, count ->

        card.possibleContests().forEach { contestId ->
            if (card.hasContest(contestId)) { // TODO versus card.votes(contestId) != null
                val contestUA = contestUAs[contestId]!!
                val assorters = cardAssortAvgs.getOrPut(contestId) { mutableMapOf() }
                contestUA.clcaAssertions.forEach { cassertion ->
                    val passorter = cassertion.assorter
                    val assortAvg = assorters.getOrPut(passorter.hashcodeDesc()) { AssortAvg() }
                    assortAvg.ncards++
                    assortAvg.totalAssort += passorter.assort(card, usePhantoms = false) // implicit use of card.
                }
            }
        }
    }

    override fun check(summary: ContestSummary) {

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
    }
}


// calculate diluted margin from assort values and poolAverages
class VerifyOAassortAvg(
    val contestsUA: List<ContestWithAssertions>,
    val show: Boolean = false
): VerifyVisitor {
    override val result = VerifyResults("verifyOAassortAvg")
    var allOk = true

    // sum all the assorter values in one pass across all the cards, using PoolAverage when card is in a pool
    val cardAssortAvgs = mutableMapOf<Int, MutableMap<String, AssortAvg>>()  // contest -> assorter -> average
    val contestUAs = contestsUA.associateBy { it.id }

    override val visitor: (AuditableCard, Int) -> Unit = { card, count ->

        card.possibleContests().forEach { contestId ->
            // if (card.hasContest(contestId)) {
            val contestUA = contestUAs[contestId]!!
            val avgs = cardAssortAvgs.getOrPut(contestId) { mutableMapOf() }
            contestUA.clcaAssertions.forEach { cassertion ->
                if (cassertion.cassorter is OneAuditClcaAssorter) { //  may be Raire
                    val oaCassorter = cassertion.cassorter
                    val passorter = oaCassorter.assorter
                    val assortAvg = avgs.getOrPut(passorter.hashcodeDesc()) { AssortAvg() }
                    val assortVal = if (card.poolId() != null)
                        oaCassorter.poolAverages.assortAverage[card.poolId()!!]!!
                    else
                        passorter.assort(card, usePhantoms = false)

                    assortAvg.totalAssort += assortVal
                    assortAvg.ncards++
                }
            }
            // }
        }
    }

    override fun check(summary: ContestSummary) {

        // compare the assortAverage with the margin in passorter.
        cardAssortAvgs.forEach { (contestId, cardAssortAvg) ->
            val contestUA = contestUAs[contestId]
            if (contestUA == null) {
                throw RuntimeException("missing ${contestId}")
            }
            contestUA.clcaAssertions.forEach { cassertion ->
                val cassorter = cassertion.cassorter
                val passorter = cassertion.assorter
                if (cardAssortAvg[passorter.hashcodeDesc()] != null) {  //  may be Raire
                    val assortAvg = cardAssortAvg[passorter.hashcodeDesc()]!!
                    val margin = cassorter.assorterMargin
                    if (!doubleIsClose(margin, assortAvg.margin())) {
                        if (contestId == 226)
                            print("")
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
    }
}
