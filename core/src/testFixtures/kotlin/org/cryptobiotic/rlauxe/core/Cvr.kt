package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.AuditableCard.Companion.fromVotes
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.Closer
import org.cryptobiotic.rlauxe.util.ContestTabulation
import kotlin.use

// abbreviated AuditableCard for testing code only
data class Cvr(
    val id: String, // ballot identifier
    val votes: Map<Int, IntArray>, // contest -> list of candidates voted for; for IRV, ranked first to last
    val phantom: Boolean = false,
    val poolId: Pair<String, Int>? = null, // need to pass county name in here
    var styleIsExact: Boolean = true
): CvrIF {

    init {
        require(id.indexOf(',') < 0) { "cvr.id='$id' must not have commas"} // must not have nasty commas
    }

    constructor(oldCvr: Cvr, votes: Map<Int, IntArray>) : this(oldCvr.id, votes, oldCvr.phantom)
    constructor(contest: Int, ranks: List<Int>): this( "testing", mapOf(contest to ranks.toIntArray())) // for quick testing

    fun toCard(index: Int, prn: Long): AuditableCard {
        val county = if (this.poolId != null)  this.poolId.first else CardStyle.fromCvrStyle.county
        return fromVotes(this.id, county, "", index, prn, this.phantom, styleId = CardStyle.fromCvrStyle.id,
            votes=this.votes, poolId=this.poolId?.second, ) // .setStyle(CardStyle.fromCvrStyle) TODO we dont know the style
    }

    val poolIdInt: Int? = if (poolId == null) null else poolId.second

    override fun id() = id
    override fun phantom() = phantom

    override fun hasContest(contestId: Int): Boolean = votes[contestId] != null
    override fun votes(contestId: Int): IntArray? = votes[contestId]

    // OA bassort() uses poolId to branch between pooled and Cvr cards
    override fun poolId() = poolId
    override fun styleIsExact() = styleIsExact

    // Let 1candidate(bi) = 1 if ballot i has a mark for candidate, and 0 if not; SHANGRLA section 2, page 4
    override fun hasMarkFor(contestId: Int, candidateId: Int): Int {
        val contestVotes = votes[contestId]
        return if (contestVotes == null) 0
               else if (contestVotes.contains(candidateId)) 1 else 0
    }

    override fun toString() = buildString {
        append("$id ($phantom) ")
        if (poolId != null) append(" poolId=$poolId: ")
        votes.forEach { (key, value) -> append(" $key: ${value.contentToString()}")}
    }

    //// overriding because of IntArray
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Cvr

        if (phantom != other.phantom) return false
        if (id != other.id) return false
        if (votes.size != other.votes.size) return false
        for ((contestId, candidates) in votes) {
            if (!candidates.contentEquals(other.votes[contestId])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = phantom.hashCode()
        result = 31 * result + id.hashCode()
        votes.forEach { (contestId, candidates) -> result = 31 * result + contestId.hashCode() + candidates.contentHashCode() }
        return result
    }
}

fun AuditableCard.toCvr() = Cvr(id, votes()!!, phantom, poolId())


// cvrs for single contest
fun makePhantomCvrs(
    contestId: Int,
    nphantoms: Int,
    prefix: String = "phantom-",
): List<Cvr> {
    val results = mutableListOf<Cvr>()
    repeat(nphantoms) {
        val votes = mapOf( contestId to intArrayOf() )
        results.add(Cvr("$prefix$it", votes, phantom = true))
    }
    return results
}

// cvrs for multiple contests
fun makePhantomCvrs(
    contests: List<ContestIF>,
    prefix: String = "phantom-",
): List<Cvr> {

    val phantoms = mutableListOf<Cvr>()
    for (contest in contests) {
        phantoms.addAll(makePhantomCvrs(contest.id, contest.Nphantoms(), prefix))
    }
    return phantoms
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
