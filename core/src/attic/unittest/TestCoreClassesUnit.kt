package org.cryptobiotic.rlauxe.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestCoreClassesUnit {

    @Test
    fun testContestAssertionSelectionAndPopulationBounds() {
        val info = pluralityInfo()
        val contest = Contest(info, mapOf(1 to 8, 2 to 5, 3 to 1), Nc = 20, Ncast = 18)
        val withClcaAssertions = ContestWithAssertions(contest, isClca = true, NpopIn = 24).addStandardAssertions()

        assertEquals(24, withClcaAssertions.Npop)
        assertEquals(2, withClcaAssertions.Nphantoms)
        assertEquals(2, withClcaAssertions.assertions.size)
        assertEquals(2, withClcaAssertions.clcaAssertions.size)
        assertEquals(2.0 / 24.0, withClcaAssertions.phantomRate())
        assertEquals(3.0 / 24.0, withClcaAssertions.minMargin()!!, 1e-12)
        assertEquals(1.0 / (2.0 - 3.0 / 24.0), withClcaAssertions.minNoerror()!!, 1e-12)
        assertEquals(3, withClcaAssertions.marginInVotes())
        assertEquals(3.0 / 8.0, withClcaAssertions.minRecountMargin()!!)
        assertIs<ClcaAssertion>(withClcaAssertions.minAssertion())
        assertEquals(1, withClcaAssertions.minAssertion()!!.winner)
        assertEquals(2, withClcaAssertions.minAssertion()!!.loser)

        val polling = ContestWithAssertions(contest, isClca = false, NpopIn = 10).addStandardAssertions()
        assertEquals(contest.Nc, polling.Npop)
        assertEquals(0, polling.clcaAssertions.size)
        assertEquals(2, polling.assertions().size)
        assertEquals(3.0 / contest.Nc, polling.minMargin()!!, 1e-12)
        assertIs<Assertion>(polling.minAssertion())
        assertTrue(polling.minAssertionDifficulty().contains("votes=8/5"))
    }

    @Test
    fun testContestAssertionPreAuditStatusesAndEmptyAssertions() {
        val twoCandidateInfo = ContestInfo(
            name = "Unopposed",
            id = 8,
            candidateNames = linkedMapOf("A" to 1),
            choiceFunction = SocialChoiceFunction.PLURALITY,
        )
        val noLosers = ContestWithAssertions(
            Contest(twoCandidateInfo, mapOf(1 to 5), Nc = 5, Ncast = 5),
            isClca = false,
        ).addStandardAssertions()
        assertEquals(org.cryptobiotic.rlauxe.betting.TestH0Status.NoLosers, noLosers.preAuditStatus)
        assertTrue(noLosers.assertions.isEmpty())
        assertNull(noLosers.minPollingAssertion())
        assertNull(noLosers.minAssertion())
        assertNull(noLosers.minMargin())
        assertEquals("N/A", noLosers.minAssertionDifficulty())

        val thresholdInfo = ContestInfo(
            name = "Threshold",
            id = 9,
            candidateNames = linkedMapOf("A" to 1, "B" to 2),
            choiceFunction = SocialChoiceFunction.THRESHOLD,
            minFraction = 0.75,
        )
        val noWinners = ContestWithAssertions(
            Contest(thresholdInfo, mapOf(1 to 2, 2 to 1), Nc = 4, Ncast = 4),
            isClca = false,
        ).addStandardAssertions()
        assertEquals(org.cryptobiotic.rlauxe.betting.TestH0Status.NoWinners, noWinners.preAuditStatus)
        assertTrue(noWinners.assertions.isEmpty())
        assertNull(noWinners.minAssertion())
    }

    private fun pluralityInfo() = ContestInfo(
        name = "General",
        id = 7,
        candidateNames = linkedMapOf("A" to 1, "B" to 2, "C" to 3),
        choiceFunction = SocialChoiceFunction.PLURALITY,
    )
}