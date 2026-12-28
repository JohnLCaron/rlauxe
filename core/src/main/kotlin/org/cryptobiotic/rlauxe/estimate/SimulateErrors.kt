package org.cryptobiotic.rlauxe.estimate

import org.cryptobiotic.rlauxe.core.AuditableCard
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.util.roundUp
import kotlin.random.Random

class SimulateErrors(val errorRate: Double?, infos: List<ContestInfo>) {
    val everyNth = if (errorRate != null) roundUp(1.0 / errorRate) else 0
    val contestCandIds = infos.associate { it.id to it.candidateIds.toIntArray() }
    val random = Random.Default

    fun flipChoices(org: AuditableCard): AuditableCard {
        if (errorRate == null) return org

        var changed = false
        val votes = mutableListOf<Pair<Int, IntArray>>()
        org.contestIds.forEach { id ->
            val candIds = contestCandIds[id]
            if (candIds != null) { // assume that those have been removed from the audit
                val contestVote = if (candIds.size > 1 && random.nextInt(everyNth) == 0) { // TODO test multiple winners
                    changed = true
                    val choiceIdx = random.nextInt(candIds.size) // the index of the random choice
                    var newVotes = intArrayOf(candIds[choiceIdx]) // the cand id of the new choice
                    if (newVotes.contentEquals(org.votes(id)!!)) newVotes = intArrayOf() // if equals old vote, change to undervote
                    Pair(id, newVotes)
                } else {
                    Pair(id, org.votes(id)!!)
                }
                votes.add(contestVote)
            }
        }
        return if (!changed) org else org.replaceVotes(votes.toMap())
    }
}