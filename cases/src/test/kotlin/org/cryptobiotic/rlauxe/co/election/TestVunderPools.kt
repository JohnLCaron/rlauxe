package org.cryptobiotic.rlauxe.co.election

import org.cryptobiotic.rlauxe.core.ClcaAssertion
import org.cryptobiotic.rlauxe.estimate.VunderPools
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.margin2mean
import org.cryptobiotic.rlauxe.workflow.PersistedWorkflow
import kotlin.test.Test
import kotlin.use

class TestVunderPools {
    val topdir = "$cases/corla/2020"

    @Test
    fun testVunderPools() {
        val auditRecord = AuditRecord.read(topdir)!!
        val workflow = PersistedWorkflow(auditRecord)
        val mvrManager = workflow.auditManager()
        val pools = mvrManager.pools()!!
        val styles = mvrManager.styles()
        val contestUA = auditRecord.contests.find { it.id == 472 }!!
        val minAssertion = contestUA.minAssertion()!!

        val cassertion = minAssertion as ClcaAssertion // minimum noerror
        val oacassorter = cassertion.cassorter as OneAuditClcaAssorter
        val passorter = oacassorter.assorter
        val assortAvg = oacassorter.poolAverages.assortAverage[Pair("Baca", 113)]!!
        val vunderPools = VunderPools(pools)

        val poolBaca = pools.find { it.countyId() == Pair("Baca", 113)}!!
        val tab = poolBaca.contestTab(472)!!
        val calcMargin = passorter.calcMarginFromRegVotes(tab.votes, poolBaca.ncards())
        val calcAvg = margin2mean(calcMargin)
        println("stored assort avg = $assortAvg  calcAvg = $calcAvg ncards = ${poolBaca.ncards()}")

        val sortedManifest = mvrManager.cardManifest()
        val cardIterator = sortedManifest.iterator()

        val stopwatch = Stopwatch()
        var count = 0
        var count472 = 0
        var welford = Welford()
        var bwelford = Welford()

        cardIterator.use { sortedCardIter ->
            while (sortedCardIter.hasNext()) {
                val card = sortedCardIter.next()
                if (card.inPool() && card.hasContest(472)) {
                    val mvr = vunderPools.simulatePooledCard(card)
                    val bassortValue = oacassorter.bassort(mvr, card)
                    bwelford.update(bassortValue)

                    count472++
                    if (count472 % 100 == 0) println("$count472: $card has bassortValue= ${bassortValue}")
                }
                count++
            }
        }
        println("counted $count472 out of $count cards took $stopwatch")
        println("   measured bassort = $bwelford")
    }
}