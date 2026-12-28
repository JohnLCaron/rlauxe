package org.cryptobiotic.rlauxe.auditcenter

import org.cryptobiotic.rlauxe.co.election.Co2026P
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import org.cryptobiotic.rlauxe.co.auditcenter.ManifestCompare
import kotlin.test.assertEquals

// turns out this isnt the canonical state manifest because its been sorted lexically on batchId.
// Also Broomfield is alphabetic.  too bad, not very useful.
class TestStateManifest {

    // @Test
    fun testAgainstManifestCompareFile() {
        val stateInput = Co2026P()
        val stateManifest = stateInput.statewideManifest()
        val stateBatches = stateManifest.batchInterator()
        val mcs: List<ManifestCompare> = ManifestCompare.readFromFile("$auditcenter/2026/primary/finalReports/CountyBallotManifestToCVRcomparison.csv")
        val mcsIter = mcs.iterator()

        while (stateBatches.hasNext()) {
            val stateBatch = stateBatches.next()
            if (!mcsIter.hasNext()) throw RuntimeException("ran out")
            val mc = mcsIter.next()
            assertEquals(mc.countyName, stateBatch.countyName)
            assertEquals(mc.scannerId, stateBatch.tabulatorNum)
            assertEquals(mc.batchId, stateBatch.batchId)
            assertEquals(mc.countPerManifest, stateBatch.nballotCards)
            println(mc)
        }
    }
}