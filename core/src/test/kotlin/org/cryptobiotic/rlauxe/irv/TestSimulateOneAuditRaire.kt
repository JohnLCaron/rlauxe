package org.cryptobiotic.rlauxe.irv

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.verify.AssortAvg
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.core.COUNTY
import org.cryptobiotic.rlauxe.oneaudit.TausOA
import org.cryptobiotic.rlauxe.util.doublePrecision
import org.cryptobiotic.rlauxe.util.mean2margin
import org.cryptobiotic.rlauxe.util.tabulateCards
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class TestSimulateOneAuditRaire {
    val N = 50000
    val ncontests = 40
    val marginRange = 0.01..0.20
    val underVotePct = 0.04
    val phantomPct = 0.0

    val rcontestUA: RaireContestWithAssertions
    val rcontest: IrvContest
    val cards: List<AuditableCard>
    val infos: Map<Int, ContestInfo>
    val pools: List<CardPool>

    init {
        val minMargin = marginRange.start + Random.nextDouble(marginRange.endInclusive - marginRange.start)
        // TODO possible OOM here when ncards = 8
        val makeRaireContestResult = simulateOneAuditRaire(
            N = N, contestId = 111, ncands = 4, minMargin = minMargin, phantomPct = phantomPct,
            poolPct = 11, quiet = true
        )
        rcontestUA = makeRaireContestResult.first
        cards = makeRaireContestResult.second
        pools = makeRaireContestResult.third
        rcontest = rcontestUA.contest as IrvContest
        infos = mapOf(rcontest.id to rcontest.info())
    }

    @Test
    fun testBasics() {
        assertEquals(N, rcontestUA.Nc)
        assertEquals(N, cards.size)

        val np = cards.count { it.phantom }
        assertEquals(rcontestUA.Nphantoms, np)

        assertEquals(listOf(0), rcontest.winners)
        assertEquals(listOf("cand0"), rcontest.winnerNames)

        rcontestUA.rassertions.forEach { println("  $it marginPct=${it.marginInVotes / N.toDouble()}") }
    }

    @Test
    fun testCvrs() {
        assertEquals(N, rcontestUA.Nc)
        assertEquals(N, cards.size)

        val np = cards.count { it.phantom }
        assertEquals(np, rcontestUA.Nphantoms)

        val cvrTab = tabulateCards(cards.iterator(), infos).values.first()
        println(cvrTab)

        pools.forEach { println(it) }

        var countPool = 0
        var countCvr = 0
        cards.forEach { cvr ->
            if (cvr.hasContest(rcontestUA.id)) {
                if (cvr.poolId != null) countPool++ else countCvr++
            }
        }

        val pool = pools.first()
        assertEquals(pool.ncards(), countPool)
    }

    @Test
    fun testMargins() {
        rcontestUA.rassertions.forEach { println("  $it marginPct=${it.marginInVotes / N.toDouble()}") }

        val minAssertion = rcontestUA.minClcaAssertion()!!
        println(minAssertion)
        val cassorter = minAssertion.cassorter
        println("cassorter dilutedMargin = ${cassorter.assorterMargin}")

        val rassorter = minAssertion.assorter as RaireAssorter
        println("rassorter dilutedMargin = ${mean2margin(rassorter.dilutedMean())}")

        val cvrTab = tabulateCards(cards.iterator(), infos).values.first()
        val irvVotes = cvrTab.irvVotes.makeVotes(rcontestUA.ncandidates)
        println("rassorter calcMargin = ${rassorter.calcMarginFromVotes(irvVotes, N)}")
    }

    @Test
    fun testPoolMargins() {
        rcontestUA.rassertions.forEach { println("  $it marginPct=${it.marginInVotes / N.toDouble()}") }

        val minAssertion = rcontestUA.minClcaAssertion()!!
        println(minAssertion)
        val cassorter = minAssertion.cassorter as OneAuditClcaAssorter
        println("cassorter dilutedMargin = ${cassorter.assorterMargin}")

        val rassorter = minAssertion.assorter as RaireAssorter
        println("rassorter dilutedMargin = ${mean2margin(rassorter.dilutedMean())}")

        val cvrTab = tabulateCards(cards.iterator(), infos).values.first()
        val irvVotes = cvrTab.irvVotes.makeVotes(rcontestUA.ncandidates)
        println("rassorter calcMargin = ${rassorter.calcMarginFromVotes(irvVotes, N)}")

        // cvrs ignore pools
        val avgIgnorePool = AssortAvg()
        cards.forEach { cvr ->
            if (cvr.hasContest(rcontestUA.id)) {
               val assortVal = rassorter.assort(cvr, usePhantoms = false)
                avgIgnorePool.totalAssort += assortVal
                avgIgnorePool.ncards++
            }
        }
        println(avgIgnorePool)
        println("avgIgnorePool.margin = ${avgIgnorePool.margin()}")

        // use pool Avg
        val avgWithPool = AssortAvg()
        cards.forEach { card ->
            if (card.hasContest(rcontestUA.id)) {
                val assortVal = if (card.poolId() != null)
                    cassorter.poolAverages.assortAverage[card.poolId()]!!
                else
                    rassorter.assort(card, usePhantoms = false)
                avgWithPool.totalAssort += assortVal
                avgWithPool.ncards++
            }
        }
        println(avgWithPool)
        println("assortAvg.margin = ${avgWithPool.margin()}")

        assertEquals(cassorter.assorterMargin, rassorter.dilutedMargin(), doublePrecision)
        assertEquals(cassorter.assorterMargin, rassorter.calcMarginFromVotes(irvVotes, N), doublePrecision)
        assertEquals(cassorter.assorterMargin, avgIgnorePool.margin(), doublePrecision)
        assertEquals(cassorter.assorterMargin, avgWithPool.margin(), doublePrecision)

        // pool margin
        println("cassorter.poolAverages.assortAverage = ${cassorter.poolAverages.assortAverage[Pair(COUNTY, 42)]}")
        val cassorterPoolMargin = mean2margin(cassorter.poolAverages.assortAverage[Pair(COUNTY, 42)]!!)
        println("cassorter.poolAverages.assortMargin = ${cassorterPoolMargin}")

        val pool = pools.first()
        val poolIrvVotes = pool.contestTab(rcontestUA.id)!!.irvVotes.makeVotes(rcontestUA.ncandidates)
        val poolIrvMargin = rassorter.calcMarginFromVotes(poolIrvVotes, pool.ncards())
        println("rassorter pool calcMargin = ${poolIrvMargin}")

        assertEquals(cassorterPoolMargin, poolIrvMargin, doublePrecision)
    }

    @Test
    fun testOneAuditRates() {
        rcontestUA.rassertions.forEach { println("  $it marginPct=${it.marginInVotes / N.toDouble()}") }

        rcontestUA.clcaAssertions.forEach { assertion ->
            val oaCassorter = assertion.cassorter as OneAuditClcaAssorter
            val target = oaCassorter.oaAssortRates
            println("oaAssortRates = ${target}")

            assertEquals(1, pools.size)
            val pool = pools.first()
            assertEquals(pool.ncards(), target.ncardsInPools)

            val poolAvg = oaCassorter.poolAverages.assortAverage[Pair(COUNTY, pool.poolId)]
            assertNotNull(poolAvg)

            val taus = TausOA(oaCassorter.assorter.upperBound(), poolAvg)
            target.rates.toList().forEachIndexed { idx, pair ->
                assertEquals(taus.tausOA[idx].first * oaCassorter.noerror(), pair.first)
            }
        }
    }
}
