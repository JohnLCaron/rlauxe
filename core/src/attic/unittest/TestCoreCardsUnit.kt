package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.util.ContestTabulation
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestCoreCardsUnit {

    @Test
    fun testCardStyleContestMembershipAndEquality() {
        val style = CardStyle("county", 4, setOf(9, 2), hasExactContests = false).setNcards(12)

        assertEquals("style4", style.name())
        assertEquals(Pair("county", 4), style.id())
        assertContentEquals(intArrayOf(2, 9), style.possibleContests())
        assertEquals(setOf(2, 9), style.contestIdSet())
        assertTrue(style.hasContest(2))
        assertFalse(style.hasContest(3))
        assertFalse(style.hasExactContests())
        assertEquals(12, style.ncards())

        val equalStyle = CardStyle("county", 4, setOf(2, 9), hasExactContests = false)
        assertEquals(style, equalStyle)
        assertEquals(style.hashCode(), equalStyle.hashCode())
        assertNotEquals(style, CardStyle("county", 4, setOf(2, 9), hasExactContests = true))
        assertNotEquals(style, CardStyle("other", 4, setOf(2, 9), hasExactContests = false))
        assertEquals("cardStyle5", CardStyle.from("county", 5, setOf(9, 2)).name())
        assertTrue(CardStyle.useVotes(CardStyle.fromCvrStyle.id))
        assertTrue(CardStyle.useVotes(CardStyle.phantomStyle.id))
        assertFalse(CardStyle.useVotes(4))
    }

    @Test
    fun testAuditableCardVotesStylesAndCopies() {
        val votes = linkedMapOf(2 to intArrayOf(20), 1 to intArrayOf(10, 11))
        val card = AuditableCard.fromVotes(
            id = "card-1",
            county = "county",
            location = "box-3",
            index = 6,
            prn = 991L,
            phantom = false,
            styleId = 7,
            votes = votes,
            poolId = 13,
        )
        val equalCard = AuditableCard.fromVotes(
            id = "card-1",
            county = "county",
            location = "box-3",
            index = 6,
            prn = 991L,
            phantom = false,
            styleId = 7,
            votes = linkedMapOf(1 to intArrayOf(10, 11), 2 to intArrayOf(20)),
            poolId = 13,
        )

        assertEquals("card-1", card.id())
        assertEquals("box-3", card.location())
        assertEquals(6, card.index())
        assertEquals(991L, card.prn())
        assertEquals(Pair("county", 13), card.poolId())
        assertContentEquals(intArrayOf(1, 2), card.contestIds)
        assertContentEquals(intArrayOf(0, 2), card.contestStarts)
        assertContentEquals(intArrayOf(10, 11, 20), card.candidates)
        assertContentEquals(intArrayOf(10, 11), card.votes(1))
        assertEquals(1, card.hasMarkFor(2, 20))
        assertEquals(0, card.hasMarkFor(2, 10))
        assertEquals(card, equalCard)
        assertEquals(card.hashCode(), equalCard.hashCode())

        val style = CardStyle("county", 7, setOf(1, 2, 3), hasExactContests = false)
        card.setStyle(style)
        assertEquals(Pair("county", 7), card.styleId())
        assertTrue(card.hasContest(3))
        assertNull(card.votes(3))
        assertFalse(card.styleIsExact())
        assertNotEquals(card, equalCard)

        val removedVotes = AuditableCard.removeVotes(card)
        assertNull(removedVotes.votes())
        assertFalse(removedVotes.hasContest(1))
        assertEquals(Pair("county", 13), removedVotes.poolId())
        val changedStyle = AuditableCard.removeVotesReplaceStyle(card, 99)
        assertEquals(Pair("county", 99), changedStyle.styleId())

        assertFailsWith<IllegalArgumentException> {
            AuditableCard.empty("wrong-style", phantom = false, styleId = Pair("county", 1))
                .setStyle(CardStyle("county", 2, setOf(1), hasExactContests = true))
        }
        val phantom = AuditableCard.empty("phantom", phantom = true, styleId = Pair("county", 1))
            .setStyle(CardStyle("county", 2, setOf(1), hasExactContests = true))
        assertTrue(phantom.phantom())
        assertTrue(phantom.styleIsExact())
    }

    @Test
    fun testCardPoolBuilderAndVoteUndervoteAccounting() {
        val info = contestInfo()
        val tab = ContestTabulation(info, mapOf(1 to 5, 2 to 3), ncards = 8)
        val builder = CardPoolBuilder.fromMinVotesNeeded(
            county = "county",
            poolName = "pool-a",
            poolId = 42,
            hasExactContests = false,
            infos = mapOf(info.id to info),
            contestTabs = mapOf(info.id to tab),
        )

        assertEquals(8, builder.ncards())
        assertContentEquals(intArrayOf(info.id), builder.possibleContests())
        assertTrue(builder.hasContest(info.id))
        assertFalse(builder.hasContest(99))
        assertEquals(0, builder.undervoteForContest(info.id))

        builder.setNcards(10).setNcardsAreFixed(true)
        assertEquals(2, builder.undervoteForContest(info.id))
        assertFailsWith<RuntimeException> { builder.setNcards(11) }

        val pool = builder.build()
        assertEquals(Pair("county", 42), pool.id())
        assertEquals("pool-a", pool.name())
        assertEquals(10, pool.ncards())
        assertEquals(2, pool.contestTab(info.id)!!.undervotes())
        assertNull(pool.contestTab(99))

        val vunder = pool.votesAndUndervotes(info.id)
        assertEquals(8, vunder.nvotes)
        assertEquals(10, vunder.ncards)
        assertEquals(2, vunder.undervotes)
        assertEquals(0, vunder.missing)
        assertEquals(mapOf(1 to 5, 2 to 3), vunder.cands())
    }

    private fun contestInfo() = ContestInfo(
        name = "General",
        id = 7,
        candidateNames = linkedMapOf("A" to 1, "B" to 2),
        choiceFunction = SocialChoiceFunction.PLURALITY,
    )
}