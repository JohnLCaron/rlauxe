package org.cryptobiotic.rlauxe.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame

class TestAssertionUnit {

    @Test
    fun testAssertionFieldsDisplayAndEquality() {
        val info = contestInfo()
        val assertion = Assertion(info, pluralityAssorter(info))

        assertEquals(1.0, assertion.upper)
        assertEquals(1, assertion.winner)
        assertEquals(2, assertion.loser)
        assertEquals("contest 7 winner: 1 loser: 2 upper: 1.0", assertion.id())
        assertEquals(
            "'General' (7)  Plurality winner=1 loser=2 reportedMargin=40.0000% dilutedMargin=30.0000%",
            assertion.toString(),
        )
        assertEquals(
            " contestInfo: 'General' (7) candidates=[1, 2] choiceFunction=PLURALITY nwinners=1 voteForN=1\n" +
                "    assorter:  Plurality winner=1 loser=2 reportedMargin=40.0000% dilutedMargin=30.0000%\n",
            assertion.show(),
        )

        val equalAssertion = Assertion(contestInfo(), pluralityAssorter(contestInfo()))
        assertNotSame(assertion, equalAssertion)
        assertEquals(assertion, equalAssertion)
        assertEquals(assertion.hashCode(), equalAssertion.hashCode())
        assertFalse(assertion.equals(null))
        assertFalse(assertion.equals("not an assertion"))
        assertFalse(assertion == Assertion(contestInfo(id = 8), pluralityAssorter(info)))
        assertFalse(assertion == Assertion(info, pluralityAssorter(info, winner = 2, loser = 1)))
    }

    @Test
    fun testClcaAssertionFieldsDisplayEqualityAndChecks() {
        val info = contestInfo()
        val cassorter = ClcaAssorter(info, pluralityAssorter(info))
        val assertion = ClcaAssertion(info, cassorter)

        assertEquals(1.0, assertion.upper)
        assertEquals(1, assertion.winner)
        assertEquals(2, assertion.loser)
        assertEquals(1.0 / (2.0 - 0.3), assertion.noerror, 1e-12)
        assertEquals("contest 7 winner: 1 loser: 2 upper: 1.0", assertion.id())
        assertEquals(
            " Plurality winner=1 loser=2 reportedMargin=40.0000% dilutedMargin=30.0000%",
            assertion.toString(),
        )
        assertEquals(
            " cassorter: ClcaAssorter for contest General (7) assorterMargin=0.3 noerror=0.58823529\n" +
                "  assorter= Plurality winner=1 loser=2 reportedMargin=40.0000% dilutedMargin=30.0000%\n",
            assertion.show(),
        )

        val equalAssertion = ClcaAssertion(contestInfo(), ClcaAssorter(contestInfo(), pluralityAssorter(contestInfo())))
        assertNotSame(assertion, equalAssertion)
        assertEquals(assertion, equalAssertion)
        assertEquals(assertion.hashCode(), equalAssertion.hashCode())
        assertFalse(assertion.equals(null))
        assertFalse(assertion.equals("not an assertion"))
        assertFalse(assertion == ClcaAssertion(contestInfo(id = 8), cassorter))
        assertFalse(assertion == ClcaAssertion(info, ClcaAssorter(info, pluralityAssorter(info, winner = 2, loser = 1))))

        val comparisonAssorterContest = contestInfo(id = 8)
        val differentCassorterOnly = ClcaAssertion(info, ClcaAssorter(comparisonAssorterContest, cassorter.assorter()))
        assertFalse(assertion == differentCassorterOnly)
        assertEquals(" cassorter not equal", assertion.checkEquals(differentCassorterOnly))

        assertEquals("", assertion.checkEquals(equalAssertion))
        assertEquals(" contestInfo not equal", assertion.checkEquals(ClcaAssertion(contestInfo(id = 8), cassorter)))
        assertEquals(
            " assorter not equal cassorter not equal",
            assertion.checkEquals(ClcaAssertion(info, ClcaAssorter(info, pluralityAssorter(info, winner = 2, loser = 1)))),
        )

        val baseAssertion = Assertion(info, cassorter.assorter())
        assertFalse(baseAssertion == assertion)
        assertFalse(assertion == baseAssertion)
    }

    private fun contestInfo(id: Int = 7) = ContestInfo(
        name = "General",
        id = id,
        candidateNames = linkedMapOf("A" to 1, "B" to 2),
        choiceFunction = SocialChoiceFunction.PLURALITY,
    )

    private fun pluralityAssorter(
        info: ContestInfo,
        winner: Int = 1,
        loser: Int = 2,
    ) = PluralityAssorter(info, winner, loser).setMargins(reportedMargin = 0.4, dilutedMargin = 0.3)
}