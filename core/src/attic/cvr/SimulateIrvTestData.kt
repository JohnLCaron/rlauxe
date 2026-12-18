package org.cryptobiotic.rlauxe.irv

import org.cryptobiotic.rlauxe.audit.AuditableCard
import kotlin.math.min
import kotlin.random.Random

// simulate cvrs for a RaireContest, doesnt call raire-java for the assertions
// used in EstimateSampleSize
data class SimulateIrvTestData(
    val contest: IrvContest,
    val minMargin: Double,
    val sampleLimits: Int?,
    val excessVotes: Int? = null,
    val quiet: Boolean = true
) {
    val ncands = contest.ncandidates
    val ncards = if (sampleLimits != null) min(contest.Nc, sampleLimits) else contest.Nc

    fun makeCvrs(): List<AuditableCard> {
        var count = 0
        val cvrs = mutableListOf<AuditableCard>()

        // TODO just makes sure the winner is chosen first ncards * minMargin more than any other candidate.
        //    kinda primitive; something better ??
        val excess = excessVotes ?: (ncards * minMargin).toInt()
        repeat(excess) {
            cvrs.add(makeCvrWithLeading0(count++))
        }
        repeat(ncards - excess - contest.Nphantoms()) {
            cvrs.add(makeCvr(count++))
        }
        repeat(contest.Nphantoms()) {
            val pcvr = AuditableCard.fromCvr("pcvr$count", mapOf(contest.id to IntArray(0)), phantom = true)
            count++
            cvrs.add(pcvr)
        }
        cvrs.shuffle()
        return cvrs
    }

    // make candidate choices where candidate 0 is the first choice
    private fun makeCvrWithLeading0(cvrIdx: Int): AuditableCard {
        // vote for a random number of candidates, including 0
        val nprefs = 1 + Random.Default.nextInt(ncands - 1)
        val prefs = mutableListOf<Int>()
        prefs.add(0) // vote for zero first
        while (prefs.size < nprefs) {
            val voteFor = Random.Default.nextInt(ncands)
            if (!prefs.contains(voteFor)) prefs.add(voteFor)
        }
        return AuditableCard.fromCvr("cvr$cvrIdx", mapOf(contest.id to prefs.toIntArray()))
    }

    // make candidate choices randomly
    private fun makeCvr(cvrIdx: Int): AuditableCard {
        // vote for a random number of candidates, including 0
        val nprefs = Random.Default.nextInt(ncands)
        val prefs = mutableListOf<Int>()
        while (prefs.size < nprefs) {
            val voteFor = Random.Default.nextInt(ncands)
            if (!prefs.contains(voteFor)) prefs.add(voteFor)
        }
        return AuditableCard.fromCvr("cvr$cvrIdx", mapOf(contest.id to prefs.toIntArray()))
    }

    override fun toString() = buildString {
        append("SimulateIrvTestData(${contest.id}} phantoms=${contest.Nphantoms()} ncards=${ncards}")
    }
}