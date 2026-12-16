package org.cryptobiotic.rlauxe.util

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.Cvr
import org.cryptobiotic.rlauxe.audit.CardPoolIF
import org.cryptobiotic.rlauxe.estimate.Vunder
import org.cryptobiotic.rlauxe.irv.VoteConsolidator
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.iterator
import kotlin.collections.toMap
import kotlin.math.max

// tabulate contest votes from cards or cvrs; can handle both regular and irv voting. mutable.
class ContestTabulation(
    override val contestId: Int,
    voteForNin: Int, //
    override val isIrv: Boolean,
    override val candidateIds: List<Int>
) : ContestTabulationIF {

    constructor(info: ContestInfo) : this(info.id, info.voteForN, info.isIrv, info.candidateIds)
    constructor(other: ContestTabulationIF) : this(other.contestId, other.voteForN, other.isIrv, other.candidateIds)
    constructor(info: ContestInfo, votes: Map<Int, Int>, ncards: Int): this(info) {
        votes.forEach{ this.addVote(it.key, it.value) }
        this.ncardsTabulated = ncards
        this.undervotes = ncards * info.voteForN - nvotes()
    }
    constructor(info: ContestInfo, votes: Map<Int, Int>): this(info) {
        votes.forEach{ this.addVote(it.key, it.value) }
    }

    override val voteForN = if (isIrv) 1 else voteForNin
    val candidateIdToIdx by lazy { candidateIds.mapIndexed { idx, id -> Pair(id, idx) }.toMap() }

    override val votes = mutableMapOf<Int, Int>() // cand -> votes
    override val irvVotes = VoteConsolidator() // candidate indexes
    // val notfound = mutableMapOf<Int, Int>() // candidate -> nvotes; track candidates on the cvr but not in the contestInfo, for debugging

    var ncardsTabulated = 0 // total cards added to the tabulation
    var novote = 0  // how many cards had no vote for this contest?
    var undervotes = 0  // how many undervotes = voteForN - nvotes
    var overvotes = 0  // how many overvotes = (voteForN < cands.size)
    var nphantoms = 0  // how many phantoms

    override fun ncards() = ncardsTabulated
    override fun undervotes() = undervotes

    override fun nvotes() = if (isIrv) irvVotes.nvotes() else votes.map { it.value }.sum()
    // override fun missing() = voteForN * ncards() - nvotes()

    fun addVotes(cands: IntArray, phantom:Boolean) {
        ncardsTabulated++

        if (phantom) {
            nphantoms++
        } else {
            if (!isIrv) addVotesReg(cands) else addVotesIrv(cands)
        }
    }

    private fun addVotesReg(cands: IntArray) {
        cands.forEach { addVote(it, 1) }
        if (voteForN < cands.size) overvotes++
        undervotes += (voteForN - cands.size)
        if (cands.isEmpty()) novote++
    }

    fun addVote(cand: Int, vote: Int) {
        val accum = votes.getOrPut(cand) { 0 }
        votes[cand] = accum + vote
    }

    fun setNcards(ncards: Int) {
        ncardsTabulated = ncards
        undervotes = ncardsTabulated * voteForN - nvotes()
    }

    // subtract this - cond: cant go below 0
    fun subtractVoteZ(cand: Int, vote: Int) {
        val accum = votes.getOrPut(cand) { 0 }
        votes[cand] = max(0, accum - vote)
    }

    fun subtractVote(cand: Int, vote: Int) {
        val accum = votes.getOrPut(cand) { 0 }
        votes[cand] = accum - vote
    }

    private fun addVotesIrv(candidateRanks: IntArray) {
        /* candidateRanks.forEach {  // track for non IRV also?
            if (candidateIdToIdx[it] == null) {
                notfound[it] = notfound.getOrDefault(it, 0) + 1
            }
        } */
        // convert to index for Raire
        val mappedVotes = candidateRanks.map { candidateIdToIdx[it] }
        if (mappedVotes.isNotEmpty()) irvVotes.addVote(mappedVotes.filterNotNull().toIntArray())
        if (candidateRanks.isEmpty()) novote++
        if (candidateRanks.isEmpty()) undervotes++
    }

    // for summing multiple tabs into this one
    override fun sum(other: ContestTabulationIF) {
        require (contestId == other.contestId)
        if (this.isIrv) {
            this.irvVotes.addVotes(other.irvVotes)
        } else {
            other.votes.forEach { (candId, nvotes) -> addVote(candId, nvotes) }
        }
        this.ncardsTabulated += other.ncards()
        this.undervotes += other.undervotes()
        // this.novote += other.novote
        // this.overvotes += other.overvotes
    }

    // subtract this - other, votes cant go below 0. not for IRV
    fun subtractZ(other: ContestTabulationIF) {
        require (contestId == other.contestId)
        if (this.isIrv) {
            throw RuntimeException("cant call subtract on IRV")
        } else {
            other.votes.forEach { (candId, nvotes) -> subtractVoteZ(candId, nvotes) }
        }
        // this.ncardsTabulated += other.ncards()
        // this.undervotes += other.undervotes()
        // this.novote += other.novote
        // this.overvotes += other.overvotes
    }

    // for summing multiple tabs into this one. not for IRV
    fun subtract(other: ContestTabulationIF) {
        require (contestId == other.contestId)
        if (this.isIrv) {
            throw RuntimeException("cant call subtract on IRV")
        } else {
            other.votes.forEach { (candId, nvotes) -> subtractVote(candId, nvotes) }
        }
        // this.ncardsTabulated += other.ncards()
        // this.undervotes += other.undervotes()
        // this.novote += other.novote
        // this.overvotes += other.overvotes
    }

    override fun votesAndUndervotes(poolId: Pair<String, Int>?, npop: Int, hasExactContests: Boolean): Vunder {
        if (isIrv) return votesAndUndervotesIrv(poolId, npop, hasExactContests)

        val voteCounts = votes.map { Pair(intArrayOf(it.key), it.value) }
        val voteSum = votes.values.sum()

        val result = if (hasExactContests) {
            // if hasExactContests, then missing has to be zero
            // val missing = npop - (undervotes + contestTab.votes.values.sum()) / contestTab.voteForN
            // 0 = npop - (undervotes + contestTab.votes.values.sum()) / contestTab.voteForN
            val undervotes = npop * voteForN - voteSum
            Vunder(contestId, poolId, voteCounts, undervotes, 0, voteForN)
        } else {
            val missing = npop - (this.undervotes + voteSum) / voteForN
            Vunder(contestId, poolId, voteCounts, this.undervotes, missing, voteForN)
        }

        return result
    }

    override fun votesAndUndervotesIrv(poolId: Pair<String, Int>?, npop: Int, hasExactContests: Boolean): Vunder {

        val voteCounts = this.irvVotes.votes.map { (hIntArray, count) ->
            // convert indices back to ids
            val idArray: List<Int> = hIntArray.array.map { candidateIds[it] }
            Pair(idArray.toIntArray(), count)
        }

        val result = if (hasExactContests) {
            // if hasExactContests, then missing has to be zero
            // val missing = npop - undervotes - irvVotes.nvotes()
            // 0 = npop - undervotes - irvVotes.nvotes()
            val undervotes = npop - irvVotes.nvotes()
            Vunder(contestId, poolId, voteCounts, undervotes, 0, voteForN)
        } else {
            val missing = npop - this.undervotes - this.irvVotes.nvotes()
            Vunder(contestId, poolId, voteCounts, this.undervotes, missing, voteForN)
        }

        return result
    }

    override fun toString(): String {
        val sortedVotes = votes.entries.sortedBy { it.key }
        return "ContestTabulation(id=${contestId} isIrv=$isIrv, voteForN=$voteForN, votes=$sortedVotes, nvotes=${nvotes()} ncards=$ncardsTabulated, undervotes=$undervotes" // , novote=$novote, overvotes=$overvotes)"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ContestTabulation) return false

        if (contestId != other.contestId) return false
        if (voteForN != other.voteForN) return false
        if (isIrv != other.isIrv) return false
        if (ncardsTabulated != other.ncardsTabulated) return false
        if (undervotes != other.undervotes) return false
        if (overvotes != other.overvotes) return false
        if (nphantoms != other.nphantoms) return false
        if (isIrv && candidateIds != other.candidateIds) return false
        if (votes != other.votes) return false
        if (irvVotes != other.irvVotes) return false

        return true
    }

    override fun hashCode(): Int {
        var result = contestId
        result = 31 * result + voteForN
        result = 31 * result + isIrv.hashCode()
        result = 31 * result + ncardsTabulated
        result = 31 * result + undervotes
        result = 31 * result + overvotes
        result = 31 * result + nphantoms
        if (isIrv) result = 31 * result + candidateIds.hashCode()
        result = 31 * result + votes.hashCode()
        result = 31 * result + irvVotes.hashCode()
        return result
    }
}

//////////////////////////////////////////////////////////////////////

// add other into the reciever
// val sumTabs = mutableMapOf<Int, ContestTabulation>()
// sumTabs.sumContestTabulations(other)
fun MutableMap<Int, ContestTabulation>.sumContestTabulations(other: Map<Int, ContestTabulationIF>) {
    other.forEach { (contestId, otherTab) ->
        val contestSum = this.getOrPut(contestId) { ContestTabulation(otherTab) }
        contestSum.sum(otherTab)
    }
}

// candVotes is a map of candidate Id to nvotes for that candidate
fun MutableMap<Int, ContestTabulation>.sumContestTabulationsFromCandVotes(info: ContestInfo, candVotes: Map<Int, Int>, ncards: Int = 1) {
    val contestSum = this.getOrPut(info.id) { ContestTabulation(info) }
    candVotes.forEach { (cand, vote) -> contestSum.addVote(cand, vote)}
    contestSum.setNcards(contestSum.ncardsTabulated + ncards)
}

fun sumContestTabulations(others: List<Map<Int, ContestTabulationIF>>):Map<Int, ContestTabulationIF>  {
    val result = mutableMapOf<Int, ContestTabulation>()
    others.forEach { other ->
        result.sumContestTabulations(other)
    }
    return result
}

// this - other, votes cant go below 0
fun MutableMap<Int, ContestTabulation>.subtractContestTabulationZ(other: Map<Int, ContestTabulationIF>) {
    other.forEach { (contestId, otherTab) ->
        val contestSum = this.getOrPut(contestId) { ContestTabulation(otherTab) }
        contestSum.subtractZ(otherTab)
    }
}

// this - other
fun MutableMap<Int, ContestTabulation>.subtractContestTabulation(other: Map<Int, ContestTabulationIF>) {
    other.forEach { (contestId, otherTab) ->
        val contestSum = this.getOrPut(contestId) { ContestTabulation(otherTab) }
        contestSum.subtract(otherTab)
    }
}

// op1 - op2
fun subtractContestTabulations(op1: Map<Int, ContestTabulationIF>, op2: Map<Int, ContestTabulationIF>): Map<Int, ContestTabulation> {
    val result = mutableMapOf<Int, ContestTabulation>()
    result.sumContestTabulations(op1)
    result.subtractContestTabulation(op2)
    return result
}

// tab1 - tab2, votes cant go below 0
fun subtractContestTabulationsZ(tab1: Map<Int, ContestTabulationIF>, tab2: Map<Int, ContestTabulationIF>): Map<Int, ContestTabulation> {
    val result = mutableMapOf<Int, ContestTabulation>()
    result.sumContestTabulations(tab1)
    result.subtractContestTabulationZ(tab2)
    return result
}

////////////////////////////////////////////////////////////////////
//// also see Vunder

// TODO only accumulates regular votes, not IRV; can we fix that?
fun tabulateOneAuditPools(cardPools: List<CardPoolIF>, infos: Map<Int, ContestInfo>): Map<Int, ContestTabulation> {
    val poolSums = infos.mapValues { ContestTabulation(it.value) }
    cardPools.forEach { cardPool ->
        infos.keys.forEach { contestId ->
            val tab = cardPool.contestTab(contestId)
            if (tab != null) {
                val poolSum = poolSums[contestId]!!
                tab.votes.forEach { (candId, nvotes) -> poolSum.addVote(candId, nvotes) }
                poolSum.ncardsTabulated += tab.ncards()
                poolSum.undervotes += tab.undervotes()
            }
        }
    }
    return poolSums
}

// return contestId -> ContestTabulation
fun tabulateCvrs(cvrs: Iterator<Cvr>, infos: Map<Int, ContestInfo>): Map<Int, ContestTabulation> {
    return tabulateCloseableCvrs(Closer(cvrs), infos)
}

// tabulates both regular and IRV over everything in the cvrs
fun tabulateCloseableCvrs(cvrs: CloseableIterator<Cvr>, infos: Map<Int, ContestInfo>): Map<Int, ContestTabulation> {
    val votes = mutableMapOf<Int, ContestTabulation>()
    cvrs.use { cvrIter ->
        while (cvrIter.hasNext()) {
            val cvr = cvrIter.next()
            for ((contestId, conVotes) in cvr.votes) {
                val info = infos[contestId]
                if (info != null) {
                    val tab = votes.getOrPut(contestId) { ContestTabulation(info) }
                    tab.addVotes(conVotes, cvr.phantom)
                }
            }
        }
    }
    return votes
}

fun tabulateCards(cards: Iterator<AuditableCard>, infos: Map<Int, ContestInfo>): Map<Int, ContestTabulation> {
    return tabulateAuditableCards(Closer(cards), infos)
}

fun tabulateAuditableCards(cards: CloseableIterator<AuditableCard>, infos: Map<Int, ContestInfo>): Map<Int, ContestTabulation> {
    return CardTabulation(cards, infos, { }).tabs
}

// tabulates both regular and IRV over everything in the cards, with visitor
// this will make tabs for any contest on a card, if the contest is present in infos
class CardTabulation(cards: CloseableIterator<AuditableCard>, infos: Map<Int, ContestInfo>, visitor: (AuditableCard) -> Any) {
    val tabs = mutableMapOf<Int, ContestTabulation>()
    var cvrCount = 0
    init {
        cards.use { cardIter ->
            while (cardIter.hasNext()) {
                val card = cardIter.next()
                cvrCount++
                // TODO this should be using hasContest() ??
                card.contestIds.forEach { contestId ->
                    val info = infos[contestId]
                    if (info != null) {
                        val tab = tabs.getOrPut(contestId) { ContestTabulation(info) }
                        if (card.votes(contestId) != null) {
                            val contestVote = card.votes(contestId)!!
                            tab.addVotes(contestVote, card.phantom())
                        } else {
                            if (card.phantom()) tab.nphantoms++
                            tab.ncardsTabulated++
                        }
                    }
                }
                visitor(card)
            }
        }
    }
}

fun tabulateNpops(countyPops: Map<String, Map<Int,Int>>): Map<Int, Int> {
    val pops = mutableMapOf<Int, Int>()
    countyPops.values.forEach { contestPops ->
        contestPops.forEach { contestId, pop ->
            val accum = pops.getOrDefault(contestId, 0)
            pops[contestId] = accum + pop
        }
    }
    return pops
}

fun tabulateNpops(cards: List<AuditableCard>, infos: List<ContestInfo>): Map<Int, Int> {
    return tabulateNpops(Closer(cards.iterator()), infos)
}

fun tabulateNpops(cards: CloseableIterator<AuditableCard>, infos: List<ContestInfo>): Map<Int, Int> {
    val pops = mutableMapOf<Int, Int>()
    cards.use { cardIter ->
        while (cardIter.hasNext()) {
            val card = cardIter.next()
            infos.forEach { info ->
                if (card.hasContest(info.id)) {
                    val pop = pops.getOrDefault(info.id, 0)
                    pops[info.id] = pop + 1
                }
            }
        }
    }
    return pops
}

