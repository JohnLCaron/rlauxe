package org.cryptobiotic.rlauxe.co.cvr

import org.cryptobiotic.rlauxe.core.AuditableCard
import org.cryptobiotic.rlauxe.core.CardStyle

//// use CorlaCvrConverter when mapping to corla canonical contests
fun CvrRow.convertToCard(county: String): AuditableCard {
    val votes = this.contestVotes.map { cv -> Pair(cv.contestId, cv.votedFor.toIntArray()) }.toMap()
    // location comes from Manifest
    return AuditableCard.fromVotes(this.imprintedId, county, "", 0, 0L, false, styleId = CardStyle.fromCvrStyle.countyId().second,
        votes=votes)
}