package org.cryptobiotic.rlauxe.workflow

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.ClcaAssertion
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.estimate.VunderPools
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Stopwatch
import kotlin.test.Test
import kotlin.use

class TestCorlaWorkflow {
    val topdir = "$cases/corla/2020temp"

    @Test
    fun testSortedManifest() {
        val auditRecord = AuditRecord.read(topdir)!!
        val workflow = PersistedWorkflow(auditRecord)
        val mvrManager = workflow.mvrManager()
        val pools = mvrManager.pools()!!
        val styles = mvrManager.styles()
        val contestUA = auditRecord.contests.find { it.id == 472 }!!
        val minAssertion = contestUA.minAssertion()!!

        val cassertion = minAssertion as ClcaAssertion // minimum noerror
        val cassorter = cassertion.cassorter

        val vunderPools = VunderPools(pools)

        val sortedManifest = mvrManager.sortedManifest()
        val cardIterator = sortedManifest.cardIterable.iterator()

        val stopwatch = Stopwatch()
        var count = 0
        var count472 = 0

        cardIterator.use { sortedCardIter ->
            while (sortedCardIter.hasNext()) {
                val card = sortedCardIter.next()
                val mvr = vunderPools.simulatePooledCard(card)
                val assortValue = 0 // cassorter.bassort(mvr, card)

                if (card.hasContest(472)) {
                    count472++
                    if (count472 % 100 == 0) println("$count472: $card has assortValue= ${assortValue}")
                }
                count++
            }
        }
        println("counted $count472 out of $count cards took $stopwatch")
    }
}