package org.cryptobiotic.rlauxe.util

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.verify.checkEquivilentVotes
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.estimate.COUNTY
import org.cryptobiotic.rlauxe.estimate.Vunder
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.estimate.makeCardsForOnePoolV
import org.cryptobiotic.rlauxe.estimate.tabulateVotesFromCards
import kotlin.random.Random

fun makeContestFromCards(
    info: ContestInfo,
    cvrs: List<AuditableCard>,
): Contest {
    val contestTabs = tabulateCards(cvrs.iterator(), mapOf(info.id to info))
    val contestTab = contestTabs[info.id]
    return if (contestTab == null)
        Contest(info, emptyMap(), 0, 0)
    else
        // the cvrs include the phantoms
        Contest(
            info,
            contestTab.votes,
            Nc=contestTab.ncardsTabulated,
            Ncast=contestTab.ncardsTabulated - contestTab.nphantoms,
            )
}

// Number of cards in each contest, return contestId -> ncards
fun cardsPerContest(cvrs: List<AuditableCard>): Map<Int, Int> {
    val d = mutableMapOf<Int, Int>()
    for (cvr in cvrs) {
        for (con in cvr.contestIds) {
            val accum = d.getOrPut(con) { 0 }
            d[con] = accum + 1
        }
    }
    return d
}

fun makeContestsFromCards(
    cvrs: List<AuditableCard>,
    choiceFunction: SocialChoiceFunction = SocialChoiceFunction.PLURALITY,
): List<Contest> {
    val votes = tabulateVotesFromCards(cvrs.iterator())
    val ncards = cardsPerContest(cvrs)
    return makeContestsFromCards(votes, ncards, choiceFunction)
}

fun makeContestsFromCards(
    votes: Map<Int, Map<Int, Int>>,  // contestId -> candidate -> votes
    cards: Map<Int, Int>, // contestId -> ncards
    choiceFunction: SocialChoiceFunction = SocialChoiceFunction.PLURALITY,
): List<Contest> {
    val svotes = votes.toSortedMap()
    val contests = mutableListOf<Contest>()

    for ((contestId, candidateMap) in svotes) {
        val scandidateMap = candidateMap.toSortedMap()

        contests.add(
            Contest(
                ContestInfo(
                    name = "contest$contestId",
                    id = contestId,
                    choiceFunction = choiceFunction,
                    candidateNames = scandidateMap.keys.associate { "candidate$it" to it },
                    nwinners=1,
                ),
                voteInput = votes[contestId]!!,
                Nc = cards[contestId]!!,
                Ncast=cards[contestId]!!,
            )
        )
    }

    return contests
}

fun makeContestFromFakeCards(info: ContestInfo, ncvrs: Int): Contest {
    val cvrs = mutableListOf<AuditableCard>()
    repeat(ncvrs) {
        val votes = mutableMapOf<Int, IntArray>()
        val choice = Random.nextInt(info.nwinners)
        votes[0] = intArrayOf(choice)
        cvrs.add(AuditableCard.fromCvr("card-$it", votes))
    }
    return makeContestFromCards(info, cvrs)
}

fun makeContestUAfromCvrs(info: ContestInfo, cvrs: List<AuditableCard>, isComparison: Boolean=true, NpopIn: Int? = null) : ContestWithAssertions {
    return ContestWithAssertions( makeContestFromCards(info, cvrs), isClca=isComparison, NpopIn = NpopIn).addStandardAssertions()
}

fun makeContestUAFromCvrs(contests: List<Contest>, cards: List<AuditableCard>, hasStyle: Boolean=true): List<ContestWithAssertions> {
    if (contests.isEmpty()) return emptyList()

    val allVotes = mutableMapOf<Int, MutableMap<Int, Int>>() // contestId -> votes (cand -> vote)
    for (card in cards) {
        card.contestIds.forEach { contestId ->
            val cands = card.votes(contestId)
            if (cands != null) {
                val accumVotes = allVotes.getOrPut(contestId) { mutableMapOf() }
                for (cand in cands) {
                    val accum = accumVotes.getOrPut(cand) { 0 }
                    accumVotes[cand] = accum + 1
                }
            }
        }
    }

    return allVotes.keys.map { conId ->
        val contest = contests.find { it.id == conId }
        if (contest == null)
            throw RuntimeException("no contest for contest id= $conId")
        val accumVotes = allVotes[conId]!!
        val contestUA = ContestWithAssertions(contest, isClca=true).addStandardAssertions()
        require(checkEquivilentVotes((contestUA.contest as Contest).votes, accumVotes))
        contestUA
    }
}

// create contests and cvrs from the given votes, undervotes, and phantoms
// candsv: candidate votes for each contest
// undervotes: undervotes for each contest
// phantoms: phantoms for each contest
// voteForNs: voteForN for each contest, default is 1
// missing: number of cards without this contest,
fun makeContestsWithUndervotesAndPhantomsCards(
    candsv: List<Map<Int, Int>>, // one for each contest
    undervotes: List<Int>,
    phantoms: List<Int>,
    voteForNs: List<Int>? = null,
    missings: List<Int>? = null
): Pair<List<Contest>, List<AuditableCard>> {

    val candsMap = candsv.mapIndexed { idx, it -> Pair(idx, it ) }.toMap()
    val phantomMap = phantoms.mapIndexed { idx, it -> Pair(idx, it ) }.toMap()

    val vunders = mutableMapOf<Int, Vunder>() // contestId -> VotesAndUndervotes
    candsv.forEachIndexed { idx: Int, candVotes: Map<Int, Int> ->  // use the idx as the Id
        val voteForN = if (voteForNs == null) 1 else voteForNs[idx]
        val missing = if (missings == null) 0 else missings[idx]
        vunders[idx] = Vunder.fromCandVotes(idx, candVotes, undervotes[idx], missing=missing, voteForN = voteForN)
    }

    var cardIndex = 1
    val vunderPool = VunderPool(vunders, poolId = Pair(COUNTY, 1), true)
    val cards = vunderPool.makeCardsForOneAuditPool() {
        val cvrId = "card-${cardIndex}"
        CardBuilder(cvrId, COUNTY, "", cardIndex++, 0, phantom = false, styleId=1, votesIn=null)
    }

        // need a pool
    // fun makeCardsForOnePoolV(vunders: Map<Int, Vunder>, pool: CardPool, startIdx: Int = 1, visit: ((CardBuilder) -> Unit)? = null): List<AuditableCard> {
    // val cvrs = makeCardsForOnePoolV(contestVotes, Pair("ballot", 42), hasExactContests = false)

    // make the infos
    val tabVotes: Map<Int, Map<Int, Int>> = tabulateVotesFromCards(cards.iterator())
    val infos = tabVotes.keys.associate { id ->
        val orgCands = candsMap[id]!!
        val candidateNames = orgCands.keys.associate { "cand$it" to it }
        val voteForN = if (voteForNs == null) 1 else voteForNs[id]
        Pair(id, ContestInfo("contest$id", id, candidateNames, SocialChoiceFunction.PLURALITY, voteForN = voteForN))
    }

    // make the contests
    val contestTabs: Map<Int, ContestTabulation> = tabulateCards(cards.iterator(), infos)
    val contests = contestTabs.map { (id, tab) ->
        val phantoms = phantomMap[id]!!
        Contest(infos[id]!!, tab.votes, tab.ncardsTabulated + phantoms, tab.ncardsTabulated)
    }

    // add the phantoms
    val phantoms = makePhantoms(COUNTY, contests)

    return Pair(contests, cards + phantoms)
}