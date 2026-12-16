package org.cryptobiotic.rlauxe.core

interface CvrIF {
    fun id(): String
    fun phantom(): Boolean
    fun poolId(): Pair<String, Int>?
    // fun styleId(): Pair<String, Int>?
    fun hasContest(contestId: Int): Boolean // Cvr: "has contest"; AuditableCard: "may have contest"
    fun hasStyle(): Boolean // for bassort

    fun votes(contestId: Int): IntArray? // contestId -> candidate ids voted for
    fun hasMarkFor(contestId: Int, candidateId: Int): Int
}

// TODO move to test only
// core abstraction for both CVR and MVR
// assumes that a vote is 0 or 1, so we just need the list of candidates that were voted for.
data class Cvr(
    val id: String, // ballot identifier
    val votes: Map<Int, IntArray>, // contest -> list of candidates voted for; for IRV, ranked first to last
    val phantom: Boolean = false,
    val poolId: Pair<String, Int>? = null, // need to pass county name in here
    var hasStyle: Boolean = true
): CvrIF {

    init {
        require(id.indexOf(',') < 0) { "cvr.id='$id' must not have commas"} // must not have nasty commas
    }

    constructor(oldCvr: Cvr, votes: Map<Int, IntArray>) : this(oldCvr.id, votes, oldCvr.phantom)
    constructor(contest: Int, ranks: List<Int>): this( "testing", mapOf(contest to ranks.toIntArray())) // for quick testing

    val poolIdInt: Int? = if (poolId == null) null else poolId.second

    override fun id() = id
    override fun phantom() = phantom

    override fun hasContest(contestId: Int): Boolean = votes[contestId] != null
    override fun votes(contestId: Int): IntArray? = votes[contestId]

    // OA bassort() uses poolId to branch between pooled and Cvr cards
    override fun poolId() = poolId
    override fun hasStyle() = hasStyle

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
