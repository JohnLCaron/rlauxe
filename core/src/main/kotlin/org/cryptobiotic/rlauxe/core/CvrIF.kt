package org.cryptobiotic.rlauxe.core

interface CvrIF {
    fun id(): String
    fun phantom(): Boolean
    fun poolId(): Pair<String, Int>?
    // fun styleId(): Pair<String, Int>?
    fun hasContest(contestId: Int): Boolean // Cvr: "has contest"; AuditableCard: "may have contest"
    fun styleIsExact(): Boolean // for bassort

    fun votes(contestId: Int): IntArray? // contestId -> candidate ids voted for
    fun hasMarkFor(contestId: Int, candidateId: Int): Int
}