package org.cryptobiotic.rlauxe.co.input

enum class AuditReason { single_county, county_wide_contest, state_wide_contest, opportunistic_benefits, none}

fun getAuditReason(s: String?): AuditReason {
    if (s == null || s.trim().isEmpty()) return AuditReason.none
    val sl = s.lowercase()
    if (sl.contains("opportun")) return AuditReason.opportunistic_benefits
    if (sl.contains("state")) return AuditReason.state_wide_contest
    if (sl.contains("single")) return AuditReason.single_county
    if (sl.contains("county")) return AuditReason.county_wide_contest
    return AuditReason.none
}