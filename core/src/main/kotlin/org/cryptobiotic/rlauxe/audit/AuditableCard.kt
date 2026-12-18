package org.cryptobiotic.rlauxe.audit

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.iterator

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

// this allows us to sample with FastSamplingCard
interface SamplingCardIF {
    fun hasContest(contestId: Int): Boolean
    fun prn(): Long
}

// AuditableCard are used for the CardManifest, and also for the Mvrs when being audited.
data class AuditableCard (
    val id: String, // enough info to find the card for a manual audit.
    val county: String, // enough info to find the card for a manual audit.
    val location: String, // enough info to find the card for a manual audit.
    val index: Int,  // index into the original, canonical list of cards, aka manifest index
    val prn: Long,   // psuedo random number
    val phantom: Boolean,
    val styleId: Int, // must have a styleId; if its in a pool, then must be the pool id
    val contestIds: IntArray,   // these 3 form the cvr.votes map. will be empty if no cvr.
    val contestStarts: IntArray,
    val candidates: IntArray,
    val poolId: Int?, // must be set if its from a OneAudit CardPool; if not OneAudit, ok to set anyway for visibility
): CvrIF, SamplingCardIF {

    // In order to use fast sampling, must have a read style set, not fromCvr or fromPhantome
    // trying to finesse if a card always has a style. During construction, it may have a style id but not a style.
    // After construction, ie during the audit, it always has a style. This allows us to delegate "possible contests"
    // to the style or cvr.votes.
    // you can change the style but not null it; could also prevent changing altogether after its set
    var style: StyleIF? = null
    fun setStyle(style: StyleIF): AuditableCard {
        if (styleId() != style.id())
            logger.warn{"AuditableCard.setStyle $styleId != ${style.id()}"}
        require(styleId() == style.id()) //  || style.name() == "unknown")
        this.style = style
        return this
    }
    fun styleId() = Pair(county, styleId)

    private val votes: Map<Int, IntArray>? by lazy {
        if (contestIds.isEmpty()) null else {
            val lastIndex = contestIds.size - 1
            val makeVotes = mutableMapOf<Int, IntArray>()
            contestIds.forEachIndexed { index, contestId ->
                val start = contestStarts[index]
                val end = if (index < lastIndex) contestStarts[index + 1] else candidates.size
                if (start > end || end > candidates.size)
                    logger.error{ "illegal range start=$start end=$end "}
                else
                    makeVotes[contestId] = candidates.sliceArray(start until end)
            }
            makeVotes.toMap()
        }
    }

    private val useCvr = CardStyle.useVotes(styleId)
    init {
        if (useCvr && votes == null) {
            throw RuntimeException("card with style fromCvr or phantom must have non-null votes")
        }
    }

    // CvrIF
    override fun id() = id
    override fun phantom() = phantom
    override fun poolId() = if (poolId != null) Pair(county, poolId) else null

    // TODO rename
    override fun hasStyle(): Boolean = if (contestIds.isNotEmpty()) true else style?.hasExactContests() ?: true /// TODO

    override fun votes(contestId: Int): IntArray? = votes?.get(contestId) // use instead of votes()

    override fun hasContest(contestId: Int): Boolean {
        return if (!useCvr && style != null) style!!.hasContest(contestId)
        else contestIds.contains(contestId)
    }
    override fun hasMarkFor(contestId: Int, candidateId: Int): Int {
        val contestVotes = votes(contestId)
        return if (contestVotes == null) 0
        else if (contestVotes.contains(candidateId)) 1 else 0
    }

    // SamplingCardIF
    override fun prn() = prn

    fun location() = location
    fun index() = index
    fun possibleContests() : IntArray {
        if (style == null)
            print("") // TODO
        return when {
            (!useCvr && style != null) -> style!!.possibleContests()
            else -> votes!!.keys.toList().sorted().toIntArray() // assumes cvrsContainUndervotes, set style if not.
        }
    }

    fun votes(): Map<Int, IntArray>? = votes  // TODO is this needed?
    // TODO fun sumVotes(): Int = if (votes == null) 0 else votes!!.values.map { it.sum() }.sum()
    fun hasExactContests() = style?.hasExactContests() ?: false  // TODO is this needed?
    // fun toCvr() = Cvr(id, votes!!, phantom, poolId())

    override fun toString() = buildString {
        append("AuditableCard(id='$id', county='$county',")
        if (location.isNotEmpty()) append(" location='$location',")
        append(" index=$index, prn=$prn, styleId=$styleId,")
        if (phantom) append(" phantom=$phantom,")
        if (poolId != null) append(" poolId=$poolId,")
        append(" votes=")
        append(voteString())
        append(")")
    }

    fun voteString() = buildString {
        if (votes == null) append("null") else {
            votes!!.forEach { (key, value) ->
                if (value.size == 1)
                    append(" $key:${value[0]},") // remove the bracket
                else
                    append(" $key:${value.contentToString()},") //show bracket for 0 or > 1
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuditableCard) return false

        if (index != other.index) return false
        if (prn != other.prn) return false
        if (phantom != other.phantom) return false
        if (styleId != other.styleId) return false
        if (poolId != other.poolId) return false
        if (id != other.id) return false
        if (county != other.county) return false
        if (location != other.location) return false
        if (!contestIds.contentEquals(other.contestIds)) return false
        if (!contestStarts.contentEquals(other.contestStarts)) return false
        if (!candidates.contentEquals(other.candidates)) return false
        if (style != other.style) return false

        return true
    }

    override fun hashCode(): Int {
        var result = index
        result = 31 * result + prn.hashCode()
        result = 31 * result + phantom.hashCode()
        result = 31 * result + styleId
        result = 31 * result + (poolId ?: 0)
        result = 31 * result + id.hashCode()
        result = 31 * result + county.hashCode()
        result = 31 * result + location.hashCode()
        result = 31 * result + contestIds.contentHashCode()
        result = 31 * result + contestStarts.contentHashCode()
        result = 31 * result + candidates.contentHashCode()
        result = 31 * result + (style?.hashCode() ?: 0)
        return result
    }

    companion object {
        private val logger = KotlinLogging.logger("AuditableCard")

        /* DO NOT USE only used in testing TODO get rid of
        fun fromCvr(cvr: Cvr, index: Int, prn: Long): AuditableCard {
            val county = if (cvr.poolId != null)  cvr.poolId!!.first else CardStyle.fromCvrStyle.county
            return fromVotes(cvr.id, county, "", index, prn, cvr.phantom, styleId = CardStyle.fromCvrStyle.id,
                votes=cvr.votes, poolId=cvr.poolId?.second, ).setStyle(CardStyle.fromCvrStyle)
        } */

        fun fromCvr(id: String, votes: Map<Int, IntArray>, poolId:Int?=null, phantom: Boolean = false): AuditableCard {
            return fromVotes(id, "", "", 0, 0, phantom, styleId = CardStyle.fromCvrStyle.id,
                votes=votes, poolId=poolId, )
        }

        fun fromVotes(id: String, // enough info to find the card for a manual audit.
                      county: String, // enough info to find the card for a manual audit.
                      location: String, // enough info to find the card for a manual audit.
                      index: Int,  // index into the original, canonical list of cards
                      prn: Long,   // psuedo random number
                      phantom: Boolean,
                      styleId: Int,
                      votes: Map<Int, IntArray>?, // if null, then empty votes
                      poolId: Int?, // must be set if its from a CardPool
        ): AuditableCard {
            val (contestIds, contestStarts, candidates) = makeFromVotes(votes)
            return AuditableCard(id, county, location, index, prn, phantom, styleId, contestIds, contestStarts, candidates, poolId)
        }

        fun empty(id: String, phantom: Boolean, styleId: Pair<String, Int>): AuditableCard {
            return fromVotes(id, styleId.first, "", 0, 0, phantom, styleId.second, null, null)
        }

        fun undervote(id: String, index:Int, styleId: Pair<String, Int>, contestId:Int, poolId: Int? = null): AuditableCard {
            return fromVotes(id, styleId.first, "", index, 0, false, styleId.second, mapOf(contestId to IntArray(0)), poolId)
        }

        fun removeVotes(org: AuditableCard): AuditableCard {
            return AuditableCard(org.id, org.county, org.location, org.index, org.prn, org.phantom, org.styleId,
                IntArray(0), IntArray(0),IntArray(0),
                org.poolId,)
        }
        fun removeVotesReplaceStyle(org: AuditableCard, replaceStyleId: Int): AuditableCard {
            return AuditableCard(org.id, org.county, org.location, org.index, org.prn, org.phantom, replaceStyleId,
                IntArray(0), IntArray(0),IntArray(0),
                org.poolId,)
        }
    }

}

//         val (contestIds, contestStarts, candidates) = makeFromVotes(cvrExport.votes)
fun makeFromVotes(votes: Map<Int, IntArray>?): Triple<IntArray, IntArray, IntArray> {
    if (votes == null) return Triple(IntArray(0), IntArray(0), IntArray(0))

    val contestIds = votes.keys.toList().sorted().toIntArray()
    val candidates = mutableListOf<Int>()
    val contestStarts = mutableListOf<Int>()
    var start = 0

    contestIds.forEach {
        val cands = votes[it]!!
        candidates.addAll(cands.toList())
        contestStarts.add(start)
        start += cands.size
    }
    return Triple(contestIds, contestStarts.toIntArray(), candidates.toIntArray())
}

fun testVotesEqual(votes: Map<Int, IntArray>?, other: Map<Int, IntArray>?): Boolean {
    if ((votes == null) != (other == null)) return false
    if (votes != null) {
        for ((contestId, candidates) in votes) {
            val otherCands = other!![contestId]
            if (!candidates.contentEquals(otherCands)) return false
        }
    }
    return true
}