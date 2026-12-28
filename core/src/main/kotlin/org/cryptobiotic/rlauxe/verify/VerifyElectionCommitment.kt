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
import org.cryptobiotic.rlauxe.persist.csv.readManifestCards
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
    val styleMap: Map<Int, StyleIF>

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
        styleMap = election.styles.associateBy { it.id }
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

        // the whole point of visitors is to only run through the cards once
        val visitors = mutableListOf <(ManifestCard, Int) -> Unit>()

        val verifyCardManifest = VerifyUnsortedCardManifest(auditType, contests, infos, styles, styleMap)
        visitors.add(verifyCardManifest.visitor)

        // only iterate through the cards once
        val contestSummary = iterateUnsortedCardManifest(election.cardManifest(), infos, results) { card, count ->
            visitors.forEach { it.invoke(card, count) }
        }

        verifyCardManifest.check(contestSummary)

        // CLCA
        if (auditType.isClca()) {
            verifyClcaAgainstCards(contests, contestSummary, results)
        }

        // OA
        if (auditType.isOA()) {
            verifyOAagainstCards(contests, contestSummary, election.pools!!, infos, results)
            verifyOApools(contests, contestSummary, election.pools, results)
        }

        return results
    }

    fun iterateUnsortedCardManifest(
        cards: CloseableIterator<ManifestCard>,
        infos: Map<Int, ContestInfo>,
        results: VerifyResults,
        visits: (ManifestCard, Int) -> Unit,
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
                val style = styleMap[card.styleId]!!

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


data class ElectionCommitment(val auditRecord: AuditRecord, val electionInfo: ElectionInfo, val contests: List<ContestWithAssertions>,
                              val styles: List<StyleIF>,
                              val pools: List<CardPoolIF>?,
) {
    // must be unsorted if its the election commiittment
    fun cardManifest(): CloseableIterator<ManifestCard> {
        return readManifestCards(auditRecord.publisher.manifestCardFile()) { it }
    }
}

// TODO do we really need to check both manifest and sorted manifest ??
class VerifyUnsortedCardManifest(
    val auditType: AuditType,
    val contestsUA: List<ContestWithAssertions>,
    val infos: Map<Int, ContestInfo>,
    val styles: Set<StyleIF>,
    val styleMap: Map<Int, StyleIF>,
): VerifyMVisitor {
    override val result =  VerifyResults("verifyCardManifest")

    val cvrTabs = mutableMapOf<Int, ContestTabulation>()
    val poolTabs = mutableMapOf<Int, ContestTabulation>()
    val countyIds = mutableSetOf<String>()

    init {
        infos.forEach { (contestId, info) ->
            cvrTabs[contestId] = ContestTabulation(info)
        }
    }

    override val visitor: (ManifestCard, Int) -> Unit = { card, count ->
        // 1. Check that all card locations and indices are unique
        val countyId = "${card.county}:${card.id}"
        if (!countyIds.add(countyId)) {
            result.addError("$count duplicate card.id ${countyId}")
        }

        val style = styleMap[card.styleId]

        // check that style exists
        if (style == null) {
            result.addError("card $count ${card.id} has style ${card.styleId} not found")
        } else {
            if (!style.isPool()) {
                style.possibleContests().forEach { contestId ->
                    if (card.votes(contestId) != null) {
                        val cvrTab = cvrTabs[contestId]!!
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

interface VerifyMVisitor {
    val result: VerifyResults
    val visitor: (ManifestCard, Int) -> Unit
    fun check(summary: ContestSummary)
}
