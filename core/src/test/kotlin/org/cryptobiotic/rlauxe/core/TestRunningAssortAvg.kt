package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.util.doublePrecision
import org.cryptobiotic.rlauxe.estimate.makeCardsByExactMean
import org.cryptobiotic.rlauxe.util.CvrBuilders
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.listToMap
import org.cryptobiotic.rlauxe.util.makeContestFromCards
import org.cryptobiotic.rlauxe.util.makeContestsWithUndervotesAndPhantomsCards
import org.cryptobiotic.rlauxe.util.margin2mean
import kotlin.test.Test
import kotlin.test.assertEquals

class TestRunningAssortAvg {

    @Test
    fun testmakeCardsByExactMean() {
        val N = 10000
        val cvrMean = 0.55

        val info = ContestInfo("standard", 0, listToMap("A", "B"),
            choiceFunction = SocialChoiceFunction.PLURALITY)

        val cvrs = makeCardsByExactMean(N, cvrMean)
        val contest = makeContestFromCards(info, cvrs)
        println("\n$contest")

        val contestUA = ContestWithAssertions(contest, isClca = false).addStandardAssertions()
        testMeanAssort(cvrs, contestUA)
    }

    @Test
    fun testWithUndervotes() {
        val candVotes = mutableListOf<Map<Int, Int>>()
        candVotes.add(mapOf(0 to 200, 1 to 123, 2 to 17))
        candVotes.add(mapOf(0 to 71, 1 to 123, 2 to 0, 3 to 77, 4 to 99))
        candVotes.add(mapOf(0 to 111, 1 to 101))

        val (contests, cvrs) = makeContestsWithUndervotesAndPhantomsCards(candVotes,
            listOf(15, 123, 3), listOf(0, 0, 0))

        val contestUA = ContestWithAssertions(contests[2], isClca = false).addStandardAssertions()
        println("\n$contestUA")
        println("ncvrs = ${cvrs.size}")
        testMeanAssort(cvrs, contestUA)
    }

    @Test
    fun testWithPhantoms() {
        val candVotes = mutableListOf<Map<Int, Int>>()
        candVotes.add(mapOf(0 to 200, 1 to 123, 2 to 17))
        candVotes.add(mapOf(0 to 71, 1 to 123, 2 to 0, 3 to 77, 4 to 99))
        candVotes.add(mapOf(0 to 111, 1 to 101))

        val (contests, cvrs) = makeContestsWithUndervotesAndPhantomsCards(candVotes,
            listOf(15, 123, 3), listOf(11, 12, 13))

        val contestUA = ContestWithAssertions(contests[1], isClca = false).addStandardAssertions()
        println("\n$contestUA")
        println("ncvrs = ${cvrs.size}")
        testMeanAssort(cvrs, contestUA)
    }

    @Test
    fun testWithPhantomsFromCvrBuilders() {
        val cvrs = CardBuilders()
            .addCvr().addContest("AvB", "0").ddone()
            .addCvr().addContest("AvB", "1").ddone()
            .addCvr().addContest("AvB", "2").ddone()
            .addCvr().addContest("AvB", "2").ddone()
            .addCvr().addContest("AvB", "2").ddone()
            // artifact of creating Contests and candidates from cvrs.
            .addCvr().addContest("AvB").addCandidate("3", 0).ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addPhantomCvr().addContest("AvB").ddone()
            .build()

        val contestInfo = ContestInfo(
            name = "AvB",
            id = 0,
            choiceFunction = SocialChoiceFunction.PLURALITY,
            candidateNames = listToMap( "0", "1", "2", "3", "4"),
        )
        val contest = makeContestFromCards(contestInfo, cvrs)
        val contestUA = ContestWithAssertions(contest, isClca = false).addStandardAssertions()

        println("\n$contestUA")
        println("ncvrs = ${cvrs.size}")
        testMeanAssort(cvrs, contestUA)
    }

    @Test
    fun testWithMissingContestsFromCvrBuilders() {
        val cvrs = CvrBuilders()
            .addCvr().addContest("AvB", "0").ddone()
            .addCvr().addContest("AvB", "1").ddone()
            .addCvr().addContest("AvB", "2").ddone()
            .addCvr().addContest("AvB", "2").ddone()
            .addCvr().addContest("AvB", "2").ddone()
            // artifact of creating Contests and candidates from cvrs.
            .addCvr().addContest("AvB").addCandidate("3", 0).ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addCvr().addContest("AvB", "4").ddone()
            .addPhantomCvr().addContest("AvB").ddone()
            // a cvr that doesnt have the contest on it
            .addCvr().addContest("other", "1").ddone()

            .build()

        val contestInfo = ContestInfo(
            name = "AvB",
            id = 0,
            choiceFunction = SocialChoiceFunction.PLURALITY,
            candidateNames = listToMap( "0", "1", "2", "3", "4"),
        )
        // here the cvrs are the contest's poulation.
        // So, as long as the diluted margin increases, its ok to have cvrs that dont actually contain the contest.
        val contest = makeContestFromCards(contestInfo, cvrs)
        val contestUA = ContestWithAssertions(contest, isClca = false).addStandardAssertions()

        println("\n$contestUA")
        println("ncvrs = ${cvrs.size}")
        testMeanAssort(cvrs, contestUA)
    }

    fun testMeanAssort(cvrs: List<AuditableCard>, contestUA: ContestWithAssertions) {
        val assorter = contestUA.assertions[0].assorter
        val tracker = AssorterMarginTracker(contestUA.id, assorter)
        cvrs.forEach {
            // println(it)
            tracker.addCvr(it)
        }
    }
}

val show = false

// each time you add a card, check that running assort mean equals running (winnerCount - loserCount) / ncards.toDouble()
class AssorterMarginTracker(val contestId: Int, val assorter: AssorterIF) {
    val welford = Welford()
    val winner = assorter.winner()
    val loser = assorter.loser()

    var winnerCount = 0
    var loserCount = 0
    var ncards = 0

    fun addCvr(cvr: Cvr) {
        val cands = cvr.votes[contestId]
        if (cands != null) {
            if (cands.contains(winner)) winnerCount++
            if (cands.contains(loser)) loserCount++
        }
        ncards++

        val assortValue = assorter.assort(cvr, usePhantoms = false)
        welford.update(assortValue)
        testMeanMargin(assortValue, cvr.phantom)
    }

    fun testMeanMargin(assortValue: Double, isPhantom: Boolean) {
        val margin = (winnerCount - loserCount) / ncards.toDouble()
        val meanFromMargin = margin2mean(margin)
        val assortMean = welford.mean
        if (show) println(" assort = ${assortValue} assortMean=$assortMean meanFromMargin=$meanFromMargin")
        // if (isPhantom) println(" assort = ${assortValue} assortMean=$assortMean meanFromMargin=$meanFromMargin")

        if (!doubleIsClose(meanFromMargin, assortMean)) {
            println(" *** assortMean=$assortMean meanFromMargin=$meanFromMargin")
        }
        assertEquals(meanFromMargin, assortMean, doublePrecision)
    }

}