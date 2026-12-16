package org.cryptobiotic.rlauxe.workflow

import au.org.democracydevelopers.raire.irv.Votes
import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.ClcaAssertion
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.estimate.VunderPools
import org.cryptobiotic.rlauxe.irv.RaireAssorter
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.margin2mean
import kotlin.collections.set
import kotlin.test.Test
import kotlin.use

class TestCorlaWorkflow {
    val topdir = "$cases/corla/2020temp"

    @Test
    fun testVunderPools() {
        val auditRecord = AuditRecord.read(topdir)!!
        val workflow = PersistedWorkflow(auditRecord)
        val mvrManager = workflow.mvrManager()
        val pools = mvrManager.pools()!!
        val styles = mvrManager.styles()
        val contestUA = auditRecord.contests.find { it.id == 472 }!!
        val minAssertion = contestUA.minAssertion()!!

        val cassertion = minAssertion as ClcaAssertion // minimum noerror
        val oacassorter = cassertion.cassorter as OneAuditClcaAssorter
        val passorter = oacassorter.assorter
        val assortAvg = oacassorter.poolAverages.assortAverage[Pair("Baca", 2)]!!
        val vunderPools = VunderPools(pools)

        val poolBaca = pools.find { it.id() == Pair("Baca", 2)}!!
        val tab = poolBaca.contestTab(472)!!
        val calcMargin = passorter.calcMarginFromRegVotes(tab.votes, poolBaca.ncards())
        val calcAvg = margin2mean(calcMargin)
        println("stored assort avg = $assortAvg  calcAvg = $calcAvg ncards = ${poolBaca.ncards()}")

        val sortedManifest = mvrManager.sortedManifest()
        val cardIterator = sortedManifest.cardIterable.iterator()

        val stopwatch = Stopwatch()
        var count = 0
        var count472 = 0
        var welford = Welford()
        var bwelford = Welford()

        cardIterator.use { sortedCardIter ->
            while (sortedCardIter.hasNext()) {
                val card = sortedCardIter.next()
                if (card.poolId() != null && card.hasContest(472)) {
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