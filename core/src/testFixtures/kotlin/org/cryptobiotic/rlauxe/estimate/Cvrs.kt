package org.cryptobiotic.rlauxe.estimate

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.util.mean2margin
import org.cryptobiotic.rlauxe.util.roundUp
import kotlin.math.roundToInt
import kotlin.random.Random

fun makeCardsByExactCount(candCounts : List<Int>, contestId:Int=0) : List<AuditableCard> {
    val cvrs = mutableListOf<AuditableCard>()
    var count = 0
    candCounts.forEachIndexed { candId, it ->
        repeat(it) {
            val votes = mutableMapOf<Int, IntArray>()
            votes[contestId] = intArrayOf(candId)
            cvrs.add(AuditableCard.fromCvr("card-$count", votes))
            count++
        }
    }
    cvrs.shuffle( Random )
    return cvrs
}

fun makeCardsByExactMean(ncards: Int, mean: Double) : List<AuditableCard> {
    val randomCvrs = mutableListOf<AuditableCard>()
    repeat(ncards) {
        val random = Random.nextDouble(1.0)
        val cand = if (random < mean) 0 else 1
        val votes = mutableMapOf<Int, IntArray>()
        votes[0] = intArrayOf(cand)
        randomCvrs.add(AuditableCard.fromCvr("card-$it", votes))
    }
    flipExactVotes(randomCvrs, mean)
    return randomCvrs
}

// change cvrs to have the exact number of votes for wantAvg
fun flipExactVotes(cvrs: MutableList<AuditableCard>, wantAvg: Double): Int {
    val ncards = cvrs.size
    val expectedAVotes = (ncards * wantAvg).roundToInt()
    val actualAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    val needToChangeVotesFromA = actualAvotes - expectedAVotes
    return add2voteOverstatements(cvrs, needToChangeVotesFromA)
}

fun makeFlippedMvrs(cvrs: List<AuditableCard>, N: Int, p2o: Double?, p1o: Double?): List<AuditableCard> {
    val mmvrs = mutableListOf<AuditableCard>()
    mmvrs.addAll(cvrs)
    if (p2o != null){
        add2voteOverstatements(mmvrs, needToChangeVotesFromA = roundUp(N * p2o))
    }
    if (p1o != null) {
        require(p1o >= 0.0)
        add1voteOverstatements(mmvrs, needToChangeVotesFromA = roundUp(N * p1o))
    }
    return mmvrs.toList()
}

// change cvrs to add the given number of one-vote overstatements.
// Note that we replace the Cvr in the list when we change it
fun add1voteOverstatements(cvrs: MutableList<AuditableCard>, needToChangeVotesFromA: Int): Int {
    if (needToChangeVotesFromA == 0) return 0
    val ncards = cvrs.size
    val startingAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    var changed = 0
    while (changed < needToChangeVotesFromA) {
        val cvrIdx = Random.nextInt(ncards)
        val cvr = cvrs[cvrIdx]
        if (cvr.hasMarkFor(0, 0) == 1) {
            val votes = mutableMapOf<Int, IntArray>()
            votes[0] = intArrayOf(2) // switch vote from 0 to other
            cvrs[cvrIdx] = AuditableCard.fromCvr(cvr.id, votes, poolId = cvr.poolId)
            changed++
        }
    }
    val checkAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    // if (debug) println("flipped = $needToChangeVotesFromA had $startingAvotes now have $checkAvotes votes for A")
    require(checkAvotes == startingAvotes - needToChangeVotesFromA)
    return changed
}


// change cvrs to add the given number of two-vote over/understatements.
// Note that we replace the Cvr in the list when we change it
fun add2voteOverstatements(cvrs: MutableList<AuditableCard>, needToChangeVotesFromA: Int): Int {
    if (needToChangeVotesFromA == 0) return 0
    val ncards = cvrs.size
    val startingAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    var changed = 0

    // we need more A votes, needToChangeVotesFromA < 0
    if (needToChangeVotesFromA < 0) {
        while (changed > needToChangeVotesFromA) {
            val cvrIdx = Random.nextInt(ncards)
            val cvr = cvrs[cvrIdx]
            if (cvr.hasMarkFor(0, 1) == 1) {
                val votes = mutableMapOf<Int, IntArray>()
                votes[0] = intArrayOf(0) // switch vote from 1 to 0
                cvrs[cvrIdx] = AuditableCard.fromCvr(cvr.id, votes, poolId = cvr.poolId)
                changed--
            }
        }
    } else {
        // we need more B votes, needToChangeVotesFromA > 0
        while (changed < needToChangeVotesFromA) {
            val cvrIdx = Random.nextInt(ncards)
            val cvr = cvrs[cvrIdx]
            if (cvr.hasMarkFor(0, 0) == 1) {
                val votes = mutableMapOf<Int, IntArray>()
                votes[0] = intArrayOf(1) // switch vote from 0 to 1
                cvrs[cvrIdx] = AuditableCard.fromCvr(cvr.id, votes, poolId = cvr.poolId)
                changed++
            }
        }
    }
    val checkAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    // if (debug) println("flipped = $needToChangeVotesFromA had $startingAvotes now have $checkAvotes votes for A")
    require(checkAvotes == startingAvotes - needToChangeVotesFromA)
    return changed
}


// Calculate the assorter margin for the CVRs containing the given contest, including the phantoms,
//    by treating the phantom CVRs as if they contain no valid vote in the contest
//    (i.e., the assorter assigns the value 1/2 to phantom CVRs). SHANGRLA section 3.4 p 12.
// It is not necessary to adjust the margins to account for those omissions. Rather, it is
//    enough to treat only the ballots that the audit attempts to find but cannot find as votes for the losers
//    (more generally, in the most pessimistic way) P2Z section 2 p. 3.

// This only agrees with reportedMargin when the cvrs are complete with undervotes and phantoms.
// Note that we rely on it.hasContest(contestId), assumes undervotes are in the cvr, ie hasStyle = true.

fun AssorterIF.calcAssortAvgFromCards(contestId: Int, cards: Iterable<AuditableCard>, usePhantoms: Boolean = false): Double {
    return cards.filter{ it.hasContest(contestId) }.map { assort(it, usePhantoms = usePhantoms) }.average()
}

/** make a Cvr (contest 0) that voted for candId */
fun makeCvr(candId: Int, name:String?=null, poolId:Int?=null, contestId:Int=0): AuditableCard {
    val votes = mutableMapOf<Int, IntArray>()
    votes[contestId] = intArrayOf(candId)
    return AuditableCard.fromCvr(name?:"card", votes, poolId=poolId)
}

//////////////////////////////////////////////////////////////////////////////////////////////
/*
fun makeCvrsByExactCount(candCounts : List<Int>) : List<Cvr> {
    val cvrs = mutableListOf<Cvr>()
    var count = 0
    candCounts.forEachIndexed { candId, it ->
        repeat(it) {
            cvrs.add(makeCvr(candId,"card-$count"))
            count++
        }
    }
    cvrs.shuffle( Random )
    return cvrs
}

/** make a Cvr (contest 0) that voted for candId */
fun makeCvr(candId: Int, name:String?=null, poolId:Int?=null, contestId:Int=0): Cvr {
    val votes = mutableMapOf<Int, IntArray>()
    votes[contestId] = intArrayOf(candId)
    return Cvr(name?:"card", votes, poolId=if (poolId==null) null else Pair(COUNTY, poolId))
}

/** make a Cvr undervote (no votes) for contest contestId */
fun makeUndervoteForContest(contestId: Int, name:String?=null): Cvr {
    val votes = mutableMapOf<Int, IntArray>()
    votes[contestId] = IntArray(0)
    return Cvr(name?:"other", votes)
}

/** make ncards Cvrs for contest 0, candidates 0 and 1, that have the exact mean for candidate 0. */
fun makeCvrsByExactMean(ncards: Int, mean: Double) : List<Cvr> {
    val randomCvrs = mutableListOf<Cvr>()
    repeat(ncards) {
        val random = Random.nextDouble(1.0)
        val cand = if (random < mean) 0 else 1
        val votes = mutableMapOf<Int, IntArray>()
        votes[0] = intArrayOf(cand)
        randomCvrs.add(Cvr("card-$it", votes))
    }
    flipExactVotes(randomCvrs, mean)
    return randomCvrs
}

///////////////////////////////////////////////////////////
// TODO how does this compare to ClcaSimulatedErrorRates ??

// change cvrs to have the exact number of votes for wantAvg
fun flipExactVotes(cvrs: MutableList<Cvr>, wantAvg: Double): Int {
    val ncards = cvrs.size
    val expectedAVotes = (ncards * wantAvg).roundToInt()
    val actualAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    val needToChangeVotesFromA = actualAvotes - expectedAVotes
    return add2voteOverstatements(cvrs, needToChangeVotesFromA)
}

fun makeFlippedMvrs(cvrs: List<Cvr>, N: Int, p2o: Double?, p1o: Double?): List<Cvr> {
    val mmvrs = mutableListOf<Cvr>()
    mmvrs.addAll(cvrs)
    if (p2o != null){
        add2voteOverstatements(mmvrs, needToChangeVotesFromA = roundUp(N * p2o))
    }
    if (p1o != null) {
        require(p1o >= 0.0)
        add1voteOverstatements(mmvrs, needToChangeVotesFromA = roundUp(N * p1o))
    }
    return mmvrs.toList()
}

// change cvrs to add the given number of one-vote overstatements.
// Note that we replace the Cvr in the list when we change it
fun add1voteOverstatements(cvrs: MutableList<Cvr>, needToChangeVotesFromA: Int): Int {
    if (needToChangeVotesFromA == 0) return 0
    val ncards = cvrs.size
    val startingAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    var changed = 0
    while (changed < needToChangeVotesFromA) {
        val cvrIdx = Random.nextInt(ncards)
        val cvr = cvrs[cvrIdx]
        if (cvr.hasMarkFor(0, 0) == 1) {
            val votes = mutableMapOf<Int, IntArray>()
            votes[0] = intArrayOf(2) // switch vote from 0 to other
            cvrs[cvrIdx] = Cvr(cvr.id, votes, poolId = cvr.poolId)
            changed++
        }
    }
    val checkAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    // if (debug) println("flipped = $needToChangeVotesFromA had $startingAvotes now have $checkAvotes votes for A")
    require(checkAvotes == startingAvotes - needToChangeVotesFromA)
    return changed
}


// change cvrs to add the given number of two-vote over/understatements.
// Note that we replace the Cvr in the list when we change it
fun add2voteOverstatements(cvrs: MutableList<Cvr>, needToChangeVotesFromA: Int): Int {
    if (needToChangeVotesFromA == 0) return 0
    val ncards = cvrs.size
    val startingAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    var changed = 0

    // we need more A votes, needToChangeVotesFromA < 0
    if (needToChangeVotesFromA < 0) {
        while (changed > needToChangeVotesFromA) {
            val cvrIdx = Random.nextInt(ncards)
            val cvr = cvrs[cvrIdx]
            if (cvr.hasMarkFor(0, 1) == 1) {
                val votes = mutableMapOf<Int, IntArray>()
                votes[0] = intArrayOf(0) // switch vote from 1 to 0
                cvrs[cvrIdx] = Cvr(cvr.id, votes, poolId = cvr.poolId)
                changed--
            }
        }
    } else {
        // we need more B votes, needToChangeVotesFromA > 0
        while (changed < needToChangeVotesFromA) {
            val cvrIdx = Random.nextInt(ncards)
            val cvr = cvrs[cvrIdx]
            if (cvr.hasMarkFor(0, 0) == 1) {
                val votes = mutableMapOf<Int, IntArray>()
                votes[0] = intArrayOf(1) // switch vote from 0 to 1
                cvrs[cvrIdx] = Cvr(cvr.id, votes, poolId = cvr.poolId)
                changed++
            }
        }
    }
    val checkAvotes = cvrs.sumOf { it.hasMarkFor(0, 0) }
    // if (debug) println("flipped = $needToChangeVotesFromA had $startingAvotes now have $checkAvotes votes for A")
    require(checkAvotes == startingAvotes - needToChangeVotesFromA)
    return changed
} */


// Calculate the assorter margin for the CVRs containing the given contest, including the phantoms,
//    by treating the phantom CVRs as if they contain no valid vote in the contest
//    (i.e., the assorter assigns the value 1/2 to phantom CVRs). SHANGRLA section 3.4 p 12.
// It is not necessary to adjust the margins to account for those omissions. Rather, it is
//    enough to treat only the ballots that the audit attempts to find but cannot find as votes for the losers
//    (more generally, in the most pessimistic way) P2Z section 2 p. 3.

// This only agrees with reportedMargin when the cvrs are complete with undervotes and phantoms.
// Note that we rely on it.hasContest(contestId), assumes undervotes are in the cvr, ie hasStyle = true.
fun AssorterIF.calcAssorterMargin(contestId: Int, cvrs: Iterable<AuditableCard>, usePhantoms: Boolean = false): Double {
    return mean2margin(calcAssortAvgFromCvrs(contestId, cvrs, usePhantoms))
}

fun AssorterIF.calcAssortAvgFromCvrs(contestId: Int, cvrs: Iterable<AuditableCard>, usePhantoms: Boolean = false): Double {
    return cvrs.filter{ it.hasContest(contestId) }.map { assort(it, usePhantoms = usePhantoms) }.average()
}



