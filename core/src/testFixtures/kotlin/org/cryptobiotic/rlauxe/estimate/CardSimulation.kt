package org.cryptobiotic.rlauxe.estimate

import org.cryptobiotic.rlauxe.core.AuditableCard
import org.cryptobiotic.rlauxe.core.CardStyle
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.core.Contest
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.core.Cvr
import org.cryptobiotic.rlauxe.core.SocialChoiceFunction
import org.cryptobiotic.rlauxe.core.CvrBuilder2
import org.cryptobiotic.rlauxe.core.StyleIF
import org.cryptobiotic.rlauxe.util.CardBuilder
import org.cryptobiotic.rlauxe.util.roundToClosest
import kotlin.Int
import kotlin.math.min
import kotlin.math.round

// TODO obsolete if estimateSampleSizes() is ?? Move to textFixtures ??

// val sim = ContestSimulation.make2wayTestContest(Nc=Nc, margin, undervotePct=underVotePct, phantomPct=phantomPct)
//var testCvrs = sim.makeCvrs() // includes undervotes and phantoms

//// used by estimateSampleSizes; for a single contest
fun simulateCardsFromMargin(Nc: Int, margin: Double, undervotePct: Double, phantomPct: Double, Npop: Int = Nc): Pair<ContestWithAssertions, List<AuditableCard>> {
    val nvotes = round(Nc * (1.0 - undervotePct - phantomPct))
    val winner = roundToClosest((margin * Nc + nvotes) / 2)
    val loser = roundToClosest(nvotes - winner)
    val Np = roundToClosest(Nc * phantomPct)
    val Nu = roundToClosest(Nc * undervotePct)
    val contest = Contest(
        ContestInfo("standard", 0, mapOf("A" to 0,"B" to 1), choiceFunction = SocialChoiceFunction.PLURALITY),
        mapOf(0 to winner, 1 to loser),
        Nc = Nc,
        Ncast = roundToClosest(nvotes + Nu)
    )
    val cu = ContestWithAssertions(contest, true, NpopIn = Npop).addStandardAssertions()
    return Pair( cu, simulateCardsForContest(cu))
}

// simulate the polling mvrs once, for all the assertions for this contest
// scale number of cvrs to config.contestSampleCutoff if that exists
fun simulateCardsForContest(contestUA: ContestWithAssertions): List<AuditableCard> {
    val contest = contestUA.contest as Contest
    val ncvrs = contestUA.Npop
    val pct = ncvrs/contestUA.Npop.toDouble()
    val missing = contestUA.Npop - (contest.Nphantoms() + contest.Nundervotes() + contest.votes.values.sum()) / contest.info.voteForN
    val voteCounts = contest.votes.map { Pair(intArrayOf(it.key), it.value) }
    val vunder = Vunder(contest.id, null, voteCounts, contest.Nundervotes(), missing, contest.info.voteForN)
    val nphantoms = roundToClosest(pct*contest.Nphantoms())
    val limit = ncvrs - nphantoms
    val cardStyle = CardStyle(COUNTY, 42, setOf(contest.id), true)
    return makeVunderCards(vunder, nphantoms, "simCvr", limit, cardStyle)
}

fun makeVunderCards(vunder: Vunder, nphantoms: Int, prefix: String, limit: Int, style: StyleIF): List<AuditableCard> {
    val vunderPicker = VunderPicker(vunder)
    val contestId = vunder.contestId

    val rcvrs = mutableListOf<AuditableCard>()
    var count = 0
    var done = false
    while (!done && count < limit) {
        val cvrId = "${prefix}-${count + 1}"
        //     constructor(id: String, county: String, location: String, style: StyleIF):
        val cvb2 = CardBuilder(cvrId, style.county, "loation", style)
        if (vunderPicker.isNotEmpty()) {
            // pick random candidates for the contest
            val useCandidates = vunderPicker.pickRandomCandidatesAndDecrement()
            // add the contest to cvr unless its a novote
            if (useCandidates != null) {
                cvb2.replaceContestVotes(contestId, useCandidates)
            }
        }

        rcvrs.add(cvb2.build())

        count++
        done = vunderPicker.isEmpty()
    }

    rcvrs.shuffle()
    return rcvrs
}
