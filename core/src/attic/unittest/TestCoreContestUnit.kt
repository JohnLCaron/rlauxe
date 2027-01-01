package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.util.ContestTabulation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TestCoreContestUnit {

    @Test
    fun testContestInfoMetadataAndValidation() {
        val info = ContestInfo(
            name = "General",
            id = 7,
            candidateNames = linkedMapOf("A" to 1, "B" to 2, "C" to 3),
            choiceFunction = SocialChoiceFunction.PLURALITY,
        )

        assertEquals(listOf(1, 2, 3), info.candidateIds)
        assertEquals(mapOf(1 to 0, 2 to 1, 3 to 2), info.candidateIdToIdx)
        assertEquals(mapOf(1 to "A", 2 to "B", 3 to "C"), info.candidateIdToName)
        assertEquals("General (7) choiceFunction=PLURALITY nwinners=1", info.show().lineSequence().first())

        assertEquals("THRESHOLD requires minFraction", assertFailsWith<IllegalArgumentException> {
            ContestInfo("Bad", 8, linkedMapOf("A" to 1), SocialChoiceFunction.THRESHOLD)
        }.message)
        assertEquals("minFraction must be between 0 and 1", assertFailsWith<IllegalArgumentException> {
            ContestInfo("Bad", 8, linkedMapOf("A" to 1), SocialChoiceFunction.THRESHOLD, minFraction = 1.1)
        }.message)
        assertTrue(assertFailsWith<IllegalArgumentException> {
            ContestInfo("Bad", 8, linkedMapOf("A" to 1, "a" to 2), SocialChoiceFunction.PLURALITY)
        }.message!!.startsWith("candidate names differ only by case:"))
        assertTrue(assertFailsWith<IllegalArgumentException> {
            ContestInfo("Bad", 8, linkedMapOf("A" to 1, "B" to 1), SocialChoiceFunction.PLURALITY)
        }.message!!.startsWith("duplicate candidate id"))
    }

    @Test
    fun testContestVoteOrderingValidationAndRunoffSelection() {
        val info = runoffInfo()
        val noMajority = Contest(info, mapOf(1 to 4, 2 to 3, 3 to 2, 4 to 1), Nc = 10, Ncast = 10)

        assertEquals(listOf(1, 2, 3, 4), noMajority.votes.keys.toList())
        assertEquals(listOf(1, 2), noMajority.winners)
        assertEquals(listOf(3, 4), noMajority.losers)
        assertEquals(listOf("A", "B"), noMajority.winnerNames)
        assertEquals(0.1, noMajority.reportedMargin(2, 3), 1e-12)
        assertEquals(0.4, noMajority.percentForCand(1), 1e-12)

        val majority = Contest(info, mapOf(1 to 6, 2 to 3, 3 to 1), Nc = 10, Ncast = 10)
        assertEquals(listOf(1), majority.winners)
        assertEquals(listOf(2, 3, 4), majority.losers)

        assertEquals("contest 9: use IrvContest for SocialChoiceFunction.IRV", assertFailsWith<IllegalArgumentException> {
            Contest(
                ContestInfo("IRV", 9, linkedMapOf("A" to 1, "B" to 2), SocialChoiceFunction.IRV),
                mapOf(1 to 1), Nc = 1, Ncast = 1,
            )
        }.message)
        assertTrue(assertFailsWith<IllegalArgumentException> {
            Contest(info, mapOf(99 to 1), Nc = 1, Ncast = 1)
        }.message!!.contains("not found in contestInfo candidateIds"))
        assertTrue(assertFailsWith<IllegalArgumentException> {
            Contest(info, mapOf(1 to 1), Nc = 1, Ncast = 2)
        }.message!!.contains("Ncast= 2 must be <= Nc = 1"))
    }

    @Test
    fun testCountyPoolsValueAndDisplay() {
        val info = pluralityInfo()
        val tab = ContestTabulation(info, mapOf(1 to 4, 2 to 3), ncards = 8)
        val style = CardStyle("county", 4, setOf(info.id), hasExactContests = false).setNcards(8)
        val pools = CountyPools("county", 12, mapOf(info.id to tab), cardCount = 8, styles = listOf(style))
        val equalPools = CountyPools("county", 12, mapOf(info.id to tab), cardCount = 8, styles = listOf(style))

        assertEquals(pools, equalPools)
        assertEquals(pools.hashCode(), equalPools.hashCode())
        assertNotEquals(pools, pools.copy(cardCount = 9))
        assertTrue(pools.toString().contains("CountyPools(countyName='county', countyPoolId=12, totalCards=8"))
        assertTrue(pools.toString().contains("cardStyle:"))
    }

    private fun runoffInfo() = ContestInfo(
        name = "Runoff",
        id = 7,
        candidateNames = linkedMapOf("A" to 1, "B" to 2, "C" to 3, "D" to 4),
        choiceFunction = SocialChoiceFunction.RUNOFF,
        nwinners = 2,
        voteForN = 1,
        minFraction = 0.5,
    )

    private fun pluralityInfo() = ContestInfo(
        name = "General",
        id = 7,
        candidateNames = linkedMapOf("A" to 1, "B" to 2, "C" to 3),
        choiceFunction = SocialChoiceFunction.PLURALITY,
    )
}