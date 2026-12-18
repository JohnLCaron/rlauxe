package org.cryptobiotic.rlauxe.util

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.core.ContestIF
// import org.cryptobiotic.rlauxe.core.Cvr

//// each contest gets separate phantom card
// you have to make sure that the contest population is increased by the phantoms that contain the contest.

/* cvrs for single contest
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

//// cvrs for multiple contests
fun makePhantomCvrs(
    contests: List<ContestIF>,
    prefix: String = "phantom-",
): List<Cvr> {

    val phantoms = mutableListOf<Cvr>()
    for (contest in contests) {
        phantoms.addAll(makePhantomCvrs(contest.id, contest.Nphantoms(), prefix))
    }
    return phantoms
} */

fun makePhantoms(
    county: String,
    contestNphantoms: Map<Int, Int>,  // contestId -> nphantoms
    startIdx: Int = 0,
    prefix: String = "phantom-",
): List<AuditableCard> {
    val phantoms = mutableListOf<AuditableCard>()
    var idx = startIdx
    contestNphantoms.forEach { (contestId, nphantoms) ->
        val votes = mapOf( contestId to intArrayOf() ) // one contest per phantom
        repeat(nphantoms) {
            val card = AuditableCard.fromVotes(id = "${prefix}${idx}", county, "", index = idx, prn = 0L, phantom = true,
                styleId=CardStyle.phantomStyle.id, poolId = null, votes=votes).setStyle(CardStyle.phantomStyle)
            phantoms.add(card)
            idx++
        }
    }
    return phantoms
}

fun makePhantoms(
    county: String,
    contests: List<ContestIF>, // use contest.Nphantoms()
    startIdx: Int = 0,
    prefix: String = "phantom-",
): List<AuditableCard> {
    var idx = startIdx

    val phantoms = mutableListOf<AuditableCard>()
    contests.forEach { contest ->
        val votes = mapOf( contest.id to intArrayOf() ) // one contest per phantom
        repeat(contest.Nphantoms()) {
            val card = AuditableCard.fromVotes(id = "${prefix}${idx}", county, location = "", index = idx, prn = 0L, phantom = true,
                    styleId=CardStyle.phantomStyle.id, poolId = null, votes=votes).setStyle(CardStyle.phantomStyle)
            phantoms.add(card)
            idx++
        }
    }
    return phantoms
}
