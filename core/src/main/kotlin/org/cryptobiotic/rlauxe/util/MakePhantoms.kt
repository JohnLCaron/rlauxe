package org.cryptobiotic.rlauxe.util

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.core.ContestIF

//// each contest gets separate phantom card
// you have to make sure that the contest population is increased by the phantoms that contain the contest.

fun makePhantomCards(
    contestNphantoms: Map<Int, Int>,
    county: String,
    prefix: String = "phantom-",
): List<AuditableCard> {
    val phantoms = mutableListOf<AuditableCard>()
    var idx = 0
    contestNphantoms.forEach { (contestId, nphantoms) ->
        val votes = mapOf( contestId to intArrayOf() )
        repeat(nphantoms) {
            val card = AuditableCard.fromVotes(id = "${prefix}${idx}", county, "", index = idx, prn = 0L, phantom = true,
                styleId=CardStyle.phantomStyle.id, poolId = null, votes=votes).setStyle(CardStyle.phantomStyle)
            phantoms.add(card)
            idx++
        }
    }
    return phantoms
}

fun makePhantomCards(
    county: String,
    contests: List<ContestIF>,
    startIdx: Int,
    prefix: String = "phantom-",
): List<AuditableCard> {
    var idx = startIdx

    val phantoms = mutableListOf<AuditableCard>()
    contests.forEach { contest ->
        val votes = mapOf( contest.id to intArrayOf() )
        repeat(contest.Nphantoms()) {
            val card = AuditableCard.fromVotes(id = "${prefix}${idx}", CardStyle.phantomStyle.county, location = "", index = idx, prn = 0L, phantom = true,
                    styleId=CardStyle.phantomStyle.id, poolId = null, votes=votes).setStyle(CardStyle.phantomStyle)
            phantoms.add(card)
            idx++
        }
    }
    return phantoms
}
