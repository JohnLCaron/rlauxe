package org.cryptobiotic.rlauxe.core

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.CardStyle.Companion.dummyStyle

// used in the unsorted manifest, before the seed is chosen
data class ManifestCard (
    val county: String, // the county that the card belongs to.
    val id: String,     // enough info to find the card for a manual audit.
    val location: String, // extra info to find the card for a manual audit.
    val styleId: Int,      // ??
    val phantom: Boolean, // ??
    val contestIds: IntArray,   // these 3 form the cvr.votes map. will be empty if no cvr.
    val contestStarts: IntArray,
    val candidates: IntArray,
) {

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

    fun votes(contestId: Int): IntArray? = votes?.get(contestId) // use instead of votes()

    fun hasContest(contestId: Int) = votes(contestId) != null
    fun hasMarkFor(contestId: Int, candidateId: Int): Int {
        val contestVotes = votes(contestId)
        return if (contestVotes == null) 0
        else if (contestVotes.contains(candidateId)) 1 else 0
    }

    fun votes(): Map<Int, IntArray>? = votes

    // data class AuditableCard (
    //    val id: String, // enough info to find the card for a manual audit.
    //    val county: String, // the county that the card belons to.
    //    val location: String, // enough info to find the card for a manual audit.
    //    val index: Int,  // index into the original, canonical list of cards, aka manifest index
    //    val prn: Long,   // psuedo random number
    //    val phantom: Boolean,
    //    val styleId: Int, // must have a styleId; if its in a pool, then must be the pool id
    //    val contestIds: IntArray,   // these 3 form the cvr.votes map. will be empty if no cvr.
    //    val contestStarts: IntArray,
    //    val candidates: IntArray,
    //    // val poolId: Int?, // must be set if its from a OneAudit CardPool; if not OneAudit, ok to set anyway for visibility
    //)
    fun toAuditableCard(index: Int, prn: Long): AuditableCard {
        return AuditableCard(id, county, location, index, prn, phantom, styleId, contestIds, contestStarts, candidates, dummyStyle)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ManifestCard) return false

        if (id != other.id) return false
        if (county != other.county) return false
        if (location != other.location) return false
        if (phantom != other.phantom) return false
        if (styleId != other.styleId) return false
        if (!contestIds.contentEquals(other.contestIds)) return false
        if (!contestStarts.contentEquals(other.contestStarts)) return false
        if (!candidates.contentEquals(other.candidates)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = styleId
        result = 31 * result + id.hashCode()
        result = 31 * result + county.hashCode()
        result = 31 * result + location.hashCode()
        result = 31 * result + phantom.hashCode()
        result = 31 * result + contestIds.contentHashCode()
        result = 31 * result + contestStarts.contentHashCode()
        result = 31 * result + candidates.contentHashCode()
        return result
    }

    companion object {
        private val logger = KotlinLogging.logger("ManifestCard")

        fun fromVotes(county: String,
                      id: String,
                      location: String,
                      styleId: Int,
                      phantom: Boolean,
                      votes: Map<Int, IntArray>?, // if null, then empty votes
        ): ManifestCard {
            val (contestIds, contestStarts, candidates) = makeFromVotes(votes)
            return ManifestCard(county, id, location, styleId, phantom, contestIds, contestStarts, candidates)
        }

        fun empty(county: String, id: String, styleId: Int, phantom: Boolean): ManifestCard {
            return fromVotes(county, id, "", styleId, phantom, null)
        }

        fun removeVotes(org: ManifestCard): ManifestCard {
            return ManifestCard(org.county, org.id, org.location, org.styleId, org.phantom, IntArray(0), IntArray(0),IntArray(0))
        }

        fun removeVotesReplaceStyle(org: ManifestCard, replaceStyleId: Int): ManifestCard {
            return ManifestCard(org.id, org.county, org.location, replaceStyleId, org.phantom, IntArray(0), IntArray(0),IntArray(0))
        }
    }

}
