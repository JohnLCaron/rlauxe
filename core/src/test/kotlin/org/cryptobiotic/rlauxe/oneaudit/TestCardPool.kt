package org.cryptobiotic.rlauxe.oneaudit

import org.cryptobiotic.rlauxe.core.tabulateCvrs
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.estimate.MultiContestTestData
import org.cryptobiotic.rlauxe.estimate.Vunder
import org.cryptobiotic.rlauxe.estimate.makeCvrsForOnePoolV
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.sumContestTabulations
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals

const val COUNTY = "county"

class TestCardPool {

    @Test
    fun testCardPoolFromCvrs() {
        val (contestOA, mvrs, cards, cardPools) =
            makeOneAuditTest(
                margin = .02,
                Nc = 50000,
                cvrFraction = .80,
                undervoteFraction = 0.10,
                phantomFraction = 0.005
            )

        val info = contestOA.contest.info()
        val infos = mapOf(info.id to info)
        val cvrTabs = tabulateCvrs(mvrs.iterator(), infos)
        val cvrTab = cvrTabs[info.id]!!

        assertEquals(cvrTab.votes, contestOA.contest.votes())
        assertEquals(cvrTab.ncardsTabulated, contestOA.contest.Nc())

        // only one pool, only one contest
        val cardPool = cardPools.first()
        assertTrue(cardPool.hasContest(info.id))
        assertFalse(cardPool.hasContest(42))
        assertEquals(1, cardPool.contestTabs.size)

        val cardPoolCvrs = cardPool
        val cardPoolCvrs2 = cardPoolCvrs.copy()
        assertEquals(cardPoolCvrs2, cardPoolCvrs)
        assertEquals(cardPoolCvrs2.hashCode(), cardPoolCvrs.hashCode())

        val poolTabs = mutableMapOf<Int, ContestTabulation>()
        poolTabs.sumContestTabulations(cardPool.contestTabs)
        assertEquals(cardPool.contestTabs, poolTabs)

        poolTabs.sumContestTabulations(cardPool.contestTabs)

        assertEquals(1, poolTabs.size)
        val tab = poolTabs.values.first()
        assertEquals(1, tab.contestId)
        val poolVotes = cardPool.contestTab(1)!!.votes
        poolVotes.forEach { (cand, vote) ->
            assertEquals(2 * vote, tab.votes[cand])
        }
    }

    @Test
    fun testAddUndervotes() {
        val test = MultiContestTestData(20, 11, 20000)
        val contestsUAs: List<ContestWithAssertions> = test.contests.map {
            ContestWithAssertions(it, isClca = true).addStandardAssertions()
        }

        val contestVotes = mutableMapOf<Int, Vunder>() // contestId -> VotesAndUndervotes
        contestsUAs.forEach { contestUA ->
            val candVotes = contestUA.contest.votes()!!
            val voteForN = contestUA.contest.info().voteForN
            val sumVotes = candVotes.map { it.value }.sum()
            val underVotes = contestUA.contest.Ncast() * voteForN - sumVotes
            contestVotes[contestUA.id] = Vunder.fromNpop(contestUA.id, underVotes, contestUA.contest.Ncast(), candVotes, voteForN)
        }

        //  TODO val cvrs2 = makeCvrsFromPopulations(test.populations)
        val cvrs = makeCvrsForOnePoolV(contestVotes, Pair("poolName", 42), test.hasExactContests)
        val infos = contestsUAs.associate { Pair(it.id, it.contest.info()) }

        val cardPools = calcOneAuditPoolsFromMvrs(COUNTY, infos, test.cardStyles, cvrs)
        // was val cardPools = CardPoolFromCvrs.makeCardPools(cvrs.iterator(), infos)
        val cardPool = cardPools.first()

        // TODO we need multi contest cvrs
        var changed = 0
        cvrs.forEach { cvr ->
            val cvru = cardPool.addUndervotes(cvr)
            if (cvr != cvru) changed++
        }
        println("changed = $changed out of ${cvrs.size}")
    }
}