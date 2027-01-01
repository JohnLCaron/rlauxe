package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.util.ContestTabulation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestCoreAssortersUnit {

    @Test
    fun testPluralityAssorterBallotsMarginsAndPoolRates() {
        val info = pluralityInfo()
        val assorter = PluralityAssorter(info, winner = 1, loser = 2).setMargins(0.2)

        assertEquals(1.0, assorter.assort(card("winner", intArrayOf(1))))
        assertEquals(0.0, assorter.assort(card("loser", intArrayOf(2))))
        assertEquals(0.5, assorter.assort(card("other", intArrayOf(3))))
        assertEquals(0.5, assorter.assort(card("undervote", intArrayOf())))
        assertEquals(0.5, assorter.assort(card("absent", null, styleContests = emptySet())))

        val phantom = card("phantom", intArrayOf(1), phantom = true)
        assertEquals(1.0, assorter.assort(phantom))
        assertEquals(0.0, assorter.assort(phantom, usePhantoms = true))

        assertEquals(0.2, assorter.calcMarginFromRegVotes(mapOf(1 to 5, 2 to 3), N = 10))
        assertEquals(0.0, assorter.calcMarginFromRegVotes(null, N = 10))
        assertEquals(0.0, assorter.calcMarginFromRegVotes(mapOf(1 to 5), N = 0))

        val tab = ContestTabulation(info, mapOf(1 to 5, 2 to 3, 3 to 2), ncards = 12)
        val rates = assorter.calcPoolRatesFromPoolTabulation(tab, Npop = 12)
        assertEquals(5.0 / 12.0, rates.winnerRate)
        assertEquals(2.0 / 12.0, rates.noneRate)
        assertEquals(3.0 / 12.0, rates.loserRate)
    }

    @Test
    fun testClcaAssorterComparisonPhantomsAndMissingExactContest() {
        val info = pluralityInfo()
        val assorter = PluralityAssorter(info, winner = 1, loser = 2).setMargins(0.2)
        val cassorter = ClcaAssorter(info, assorter)
        val winner = card("winner", intArrayOf(1))
        val loser = card("loser", intArrayOf(2))
        val phantomMvr = card("phantom-mvr", intArrayOf(), phantom = true)
        val phantomCvr = card("phantom-cvr", intArrayOf(1), phantom = true)

        assertEquals(1.0, cassorter.overstatementError(loser, winner))
        assertEquals(0.0, cassorter.bassort(loser, winner), 1e-12)
        assertEquals(1.0, cassorter.overstatementError(phantomMvr, winner))
        assertEquals(0.5, cassorter.overstatementError(loser, phantomCvr))
        assertEquals(0.5 * cassorter.noerror, cassorter.bassort(loser, phantomCvr), 1e-12)

        val nonExactMissing = card("nonexact-missing", null, exact = false, styleContests = emptySet())
        assertEquals(0.0, cassorter.overstatementError(nonExactMissing, nonExactMissing))

        val exactMissing = card("exact-missing", null, styleContests = emptySet())
        assertTrue(cassorter.overstatementError(loser, exactMissing).isNaN())
    }

    @Test
    fun testThresholdAssorterBallotsMarginsAndPoolRates() {
        val info = ContestInfo(
            name = "Threshold",
            id = 7,
            candidateNames = linkedMapOf("A" to 1, "B" to 2, "C" to 3),
            choiceFunction = SocialChoiceFunction.THRESHOLD,
            minFraction = 0.4,
        )
        val below = BelowThreshold(info, partyId = 1, t = 0.4).setMeans(0.4, 0.4)
        val above = AboveThreshold(info, candId = 1, t = 0.4).setMeans(0.6, 0.6)
        val partyVote = card("party", intArrayOf(1))
        val otherVote = card("other", intArrayOf(2))
        val undervote = card("undervote", intArrayOf())
        val phantom = card("phantom", intArrayOf(), phantom = true)
        val absent = card("absent", null, styleContests = emptySet())

        assertEquals(0.0, below.assort(partyVote))
        assertEquals(below.upperBound(), below.assort(otherVote), 1e-12)
        assertEquals(0.5, below.assort(undervote))
        assertEquals(0.5, below.assort(absent))
        assertEquals(0.5, below.assort(phantom))
        assertEquals(0.0, below.assort(phantom, usePhantoms = true))
        assertEquals(0.5, below.h(99))
        assertEquals(0.0, below.calcMarginFromRegVotes(mapOf(1 to 4, 2 to 3), N = 0))
        assertEquals(-0.2, below.calcMarginFromRegVotes(mapOf(1 to 4, 2 to 3), N = 10), 1e-12)

        assertEquals(above.upperBound(), above.assort(partyVote), 1e-12)
        assertEquals(0.0, above.assort(otherVote))
        assertEquals(0.5, above.assort(undervote))
        assertEquals(0.5, above.assort(absent))
        assertEquals(0.5, above.assort(phantom))
        assertEquals(0.0, above.assort(phantom, usePhantoms = true))
        assertEquals(0.5, above.h(99))
        assertEquals(0.0, above.calcMarginFromRegVotes(null, N = 10))
        assertEquals(0.3, above.calcMarginFromRegVotes(mapOf(1 to 4, 2 to 3), N = 10), 1e-12)

        val tab = ContestTabulation(info, mapOf(1 to 4, 2 to 3), ncards = 10)
        val belowRates = below.calcPoolRatesFromPoolTabulation(tab, Npop = 12)
        assertEquals(3.0 / 12.0, belowRates.winnerRate)
        assertEquals(3.0 / 12.0, belowRates.noneRate)
        assertEquals(4.0 / 12.0, belowRates.loserRate)

        val aboveRates = above.calcPoolRatesFromPoolTabulation(tab, Npop = 12)
        assertEquals(4.0 / 12.0, aboveRates.winnerRate)
        assertEquals(3.0 / 12.0, aboveRates.noneRate)
        assertEquals(3.0 / 12.0, aboveRates.loserRate)
    }

    private fun pluralityInfo() = ContestInfo(
        name = "General",
        id = 7,
        candidateNames = linkedMapOf("A" to 1, "B" to 2, "C" to 3),
        choiceFunction = SocialChoiceFunction.PLURALITY,
    )

    private fun card(
        id: String,
        votes: IntArray?,
        phantom: Boolean = false,
        exact: Boolean = true,
        styleContests: Set<Int> = setOf(7),
    ): AuditableCard = AuditableCard.fromVotes(
        id = id,
        county = "county",
        location = "box",
        index = 0,
        prn = id.hashCode().toLong(),
        phantom = phantom,
        styleId = 5,
        votes = if (votes == null) emptyMap() else mapOf(7 to votes),
        poolId = null,
    ).setStyle(CardStyle("county", 5, styleContests, hasExactContests = exact))
}