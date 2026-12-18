package org.cryptobiotic.rlauxe.estimate

import org.cryptobiotic.rlauxe.audit.Config
import org.cryptobiotic.rlauxe.audit.AuditType
import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.audit.StyleIF
import org.cryptobiotic.rlauxe.audit.makeFromVotes
import org.cryptobiotic.rlauxe.core.Contest
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.core.SocialChoiceFunction
import org.cryptobiotic.rlauxe.util.CardBuilder
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.makePhantoms
import org.cryptobiotic.rlauxe.util.roundToClosest
import kotlin.math.min
import kotlin.math.round
import kotlin.sequences.plus

//// used by estimateSampleSizes; for a single contest
fun simulateCvrsFromMargin(Nc: Int, margin: Double, undervotePct: Double, phantomPct: Double, Npop: Int = Nc,
                           limit: Int? = null): Pair<ContestWithAssertions, List<AuditableCard>> {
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
    val cu = ContestWithAssertions(contest, true, NpopIn = Npop)
    val config = Config.from(AuditType.CLCA, contestSampleCutoff = limit)
    return Pair( cu, simulateCvrsForContest(cu, config))
}

// simulate the polling mvrs once, for all the assertions for this contest
// scale number of cvrs to config.contestSampleCutoff if that exists
private fun simulateCvrsForContest(contestUA: ContestWithAssertions, config: Config): List<AuditableCard> {
    val contest = contestUA.contest as Contest
    val ncvrs = min( contest.Nc, config.round.sampling.contestSampleCutoff ?: Int.MAX_VALUE)
    val pct = ncvrs/contestUA.Npop.toDouble()
    val missing = contestUA.Npop - (contest.Nphantoms() + contest.Nundervotes() + contest.votes.values.sum()) / contest.info.voteForN
    val voteCounts = contest.votes.map { Pair(intArrayOf(it.key), it.value) }
    val vunder = Vunder(contest.id, null, voteCounts, contest.Nundervotes(), missing, contest.info.voteForN)
    // println("vunder = $vunder")

    // val vunder = Vunder.fromNpop(contest.id, contest.Nundervotes(), contestUA.Npop, contest.votes, contest.info.voteForN)
    val nphantoms = roundToClosest(pct*contest.Nphantoms())
    val limit = ncvrs - nphantoms
    return makeVunderCvrs(vunder, nphantoms, "simCvr", limit, null)
}

/* i think you need to do this by population, which is where you get hasExactContests
fun ContestWithAssertions.votesAndUndervotes(hasExactContests: Boolean): Vunder {
    val contest = this.contest as Contest

    val voteCounts = contest.votes.map { Pair(intArrayOf(it.key), it.value) }
    val voteSum = contest.votes.values.sum()
    val voteForN = contest.info.voteForN

    val result = if (hasExactContests) {
        // if hasExactContests, then missing has to be zero
        // val missing = npop - (undervotes + contestTab.votes.values.sum()) / contestTab.voteForN
        // 0 = npop - (undervotes + contestTab.votes.values.sum()) / contestTab.voteForN
        val undervotes = this.Npop * voteForN - voteSum
        Vunder(contest.id, null, voteCounts, undervotes, 0, voteForN)
    } else {
        val missing = this.Npop - (contest.Nundervotes() + voteSum) / voteForN
        Vunder(contest.id, null, voteCounts, contest.Nundervotes(), missing, voteForN)
    }

    return result
} */

private fun makeVunderCvrs(vunder: Vunder, nphantoms: Int, prefix: String, limit: Int, poolId: Int?): List<AuditableCard> {
    val vunderPicker = VunderPicker(vunder)
    val contestId = vunder.contestId

    val rcvrs = mutableListOf<AuditableCard>()
    var count = 0
    var done = false
    while (!done && count < limit) {
        val cvrId = "${prefix}-${count + 1}"
        //     constructor(id: String, county: String, location: String, index: Int, poolId: Int?, styleId: Int):
        val cvb2 = CardBuilder(cvrId, COUNTY, location="", index=count, poolId = poolId, styleId=poolId ?: 1) // fake style apparently?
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

    // fun makePhantoms(
    //    county: String,
    //    contestNphantoms: Map<Int, Int>,  // contestId -> nphantoms
    //    startIdx: Int = 0,
    //    prefix: String = "phantom-",
    //)
    rcvrs.addAll( makePhantoms(COUNTY, mapOf(vunder.contestId to nphantoms), count))
    rcvrs.shuffle()
    return rcvrs
}

/* Add index, styles on the fly
class CvrsToCardStylesIterator(
    val cvrs: CloseableIterator<AuditableCard>,
    phantomCvrs : List<AuditableCard>?,
    styles: List<StyleIF>?,
): CloseableIterator<AuditableCard> {

    val styleMap = styles?.associateBy{ it.contestIdSet() } ?: emptyMap()
    val allCvrs: Iterator<AuditableCard>
    var cardIndex = 0 // 0 based index

    init {
        allCvrs = if (phantomCvrs == null) {
            cvrs
        } else {
            val cardSeq = cvrs.iterator().asSequence()
            val phantomSeq = phantomCvrs.asSequence()
            (cardSeq + phantomSeq).iterator()
        }
    }

    override fun hasNext() = allCvrs.hasNext()

    override fun next(): AuditableCard {
        val org = allCvrs.next()
        val style = styleMap[org.votes.keys]
        val hasCvr = true
        val votes = if (hasCvr) org.votes else null  // removes votes for pooled data

        val styleId = when {
            (style != null) -> style.id()
            org.phantom() -> CardStyle.phantomStyle.id()
            else -> CardStyle.fromCvrStyle.id()
        }
        val (contestIds, contestStarts, candidates) = makeFromVotes(votes)
        val cardm = AuditableCard(
            id = org.id,
            county = COUNTY,
            location = "",
            index = cardIndex++,
            prn = 0,
            phantom=org.phantom,
            styleId = styleId.second,
            contestIds = contestIds,
            contestStarts = contestStarts,
            candidates = candidates,
            poolId = null
        )
        if (style != null) cardm.setStyle(style)
        return cardm
    }

    override fun close() = cvrs.close()
} */
