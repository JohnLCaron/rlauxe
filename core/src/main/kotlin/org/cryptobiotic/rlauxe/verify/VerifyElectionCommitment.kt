package org.cryptobiotic.rlauxe.verify

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import com.github.michaelbull.result.unwrapError
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.ErrorMessages
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.pfn
import org.cryptobiotic.rlauxe.util.sumContestTabulations
import org.cryptobiotic.rlauxe.workflow.*

class VerifyElectionCommitment(val topdir: String) {
    val publisher = Publisher(topdir)
    val election: ElectionCommitment
    val auditType: AuditType
    val contests: List<ContestWithAssertions>
    val infos: Map<Int, ContestInfo>
    val styles: Set<StyleIF>

    init {
        val result = readElectionCommitment(topdir)
        election = if (result.isOk) result.unwrap() else {
            println(result.unwrapError())
            throw RuntimeException(result.unwrapError().toString())
        }

        auditType = election.electionInfo.auditType
        contests = election.contests
        infos = contests.map{ it.contest.info() }.associateBy { it.id }
        styles = election.styles.toSet()
    }

    fun readElectionCommitment(topdir: String): Result<ElectionCommitment, ErrorMessages> {
        val errs = ErrorMessages("readElectionRecord from '${topdir}'")

        val auditRecord = AuditRecord.read(topdir) as AuditRecord
        val mvrManager = PersistedAuditManager(auditRecord)

        val electionInfo = auditRecord.electionInfo
        val contests = auditRecord.contests
        val styles = mvrManager.styles()
        val pools = mvrManager.pools()

        return if (errs.hasErrors()) Err(errs) else
            Ok( ElectionCommitment(auditRecord, electionInfo, contests, styles, pools))
    }

    fun verify(): VerifyResults {
        val results = VerifyResults()
        results.addMessage("---VerifyElection on $topdir")
        if (contests.size == 1) results.addMessage("  ${contests.first()} ")

        val visitors = mutableListOf <(AuditableCard, Int) -> Unit>()

        val verifyCardManifest = VerifyUnsortedCardManifest(auditType, contests, infos, styles)
        visitors.add(verifyCardManifest.visitor)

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
        val contestSummary = iterateUnsortedCardManifest(election.cardManifest(), infos, results) { card, count ->
            visitors.forEach { it.invoke(card, count) }
        }

        verifyCardManifest.check(contestSummary)


        // CLCA
        if (auditType.isClca()) {
            verifyClcaAgainstCards(contests, contestSummary, verifyVisitor.result)
            verifyVisitor.check(contestSummary)
        }

        // OA
        if (auditType.isOA()) {
            verifyOAagainstCards(contests, contestSummary, election.pools!!, infos, verifyVisitor.result)
            verifyOApools(contests, contestSummary, election.pools, verifyVisitor.result)
            verifyVisitor.check(contestSummary)
        }

        return results
    }

    // TODO do we really need to check both manifest and sorted manifest ??
    fun iterateUnsortedCardManifest(
        cards: CloseableIterator<AuditableCard>,
        infos: Map<Int, ContestInfo>,
        results: VerifyResults,
        visits: (AuditableCard, Int) -> Unit,
    ): ContestSummary {
        results.addMessage("verifyCardManifest")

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

                if (card.poolId() == null) {
                    card.possibleContests().forEach { contestId -> // TODO or use possibleContests()
                        val cvrTab = cvrTabs[contestId]!!
                        if (card.votes(contestId) != null) {
                            val cands = card.votes(contestId)!!
                            cvrTab.addVotes(cands, card.phantom())
                        }
                    }
                } else {
                    card.possibleContests().forEach { contestId ->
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


data class ElectionCommitment(val auditRecord: AuditRecord, val electionInfo: ElectionInfo, val contests: List<ContestWithAssertions>,
                              val styles: List<StyleIF>,
                              val pools: List<CardPoolIF>?,
) {
    fun cardManifest(): CloseableIterator<AuditableCard> {
        return readCardsCsvIterator(auditRecord.publisher.cardManifestFile(), AddStyles(styles))
    }
}

// TODO do we really need to check both manifest and sorted manifest ??
class VerifyUnsortedCardManifest(
    val auditType: AuditType,
    val contestsUA: List<ContestWithAssertions>,
    val infos: Map<Int, ContestInfo>,
    val styles: Set<StyleIF>,
): VerifyVisitor {
    override val result =  VerifyResults("verifyCardManifest")

    val cvrTabs = mutableMapOf<Int, ContestTabulation>()
    val poolTabs = mutableMapOf<Int, ContestTabulation>()
    val countyIds = mutableSetOf<String>()
    val indexSet = mutableSetOf<Int>()

    init {
        infos.forEach { (contestId, info) ->
            cvrTabs[contestId] = ContestTabulation(info)
        }
    }

    override val visitor: (AuditableCard, Int) -> Unit = { card, count ->
        // 1. Check that all card locations and indices are unique
        val countyId = "${card.county}:${card.id()}"
        if (!countyIds.add(countyId)) {
            result.addError("$count duplicate card.id ${countyId}")
        }
        if (!indexSet.add(card.index())) {
            result.addError("$count duplicate card.index ${card.index()}")
        }

        // check that style exists
        if (!CardStyle.useVotes(card.styleId) && !styles.contains(card.style)) {
            result.addError("card $count ${card.id()} style ${card.style} not found")
        }

        if (card.poolId() == null) {
            card.possibleContests().forEach { contestId ->
                if (card.votes(contestId) != null) {
                    val cvrTab = cvrTabs[contestId]!!
                    val cands = card.votes(contestId)!!
                    cvrTab.addVotes(cands, card.phantom())
                }
            }
        } else {
            card.possibleContests().forEach { contestId ->
                val poolTab = poolTabs.getOrPut(contestId) { ContestTabulation(infos[contestId]!!) }
                poolTab.ncardsTabulated++
            }
        }
    }

    override fun check(summary: ContestSummary) {
        if (!result.hasErrors) {
            result.addMessage("  verified that ${summary.totalCards} cards in the Manifest have no duplicate county/id or indices")
        }

        // check if tabulation agrees with diluted count
        contestsUA.forEach {
            val tab = summary.allVotes[it.id]
            if (tab == null) {
                result.addError("contest ${it.id} not found in tabulated cards")
            } else {
                if (tab.ncardsTabulated != it.Npop) {
                    result.addError("contest ${it.id} Npop ${it.Npop} disagree with cards = ${tab.ncardsTabulated}")
                }
            }
        }

        // 3. If hasStyle, check that the count of phantom cards containing a contest = Contest.Nc - Contest.Ncast.
        // 4. If hasStyle, check that the count of non-phantom cards containing a contest = Contest.Ncast.
        if (auditType.isClca()) {
            var allOk = true
            contestsUA.forEach { contestUA ->
                val contestTab = summary.allVotes[contestUA.id]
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

interface VerifyVisitor {
    val result: VerifyResults
    val visitor: (AuditableCard, Int) -> Unit
    fun check(summary: ContestSummary)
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
