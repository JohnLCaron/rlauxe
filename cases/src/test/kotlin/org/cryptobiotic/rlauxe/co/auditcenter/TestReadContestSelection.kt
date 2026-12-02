package org.cryptobiotic.rlauxe.co.auditcenter

import org.cryptobiotic.rlauxe.co.input.makeCountyStrata
import org.cryptobiotic.rlauxe.corlaInput.Statewide2026General
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import kotlin.test.Test

class TestReadContestSelection {
    fun roundSelection(round: Int) = "$auditcenter/2020/general/round_${round}/contest_selection.csv"
    // override val contestSelectionFile = "$ac/2020/general/round_3/contest_selection.csv"

    @Test
    fun testContestSelection() {
        val (round1, dbs1) = testContestSelection(1, emptyMap())
        val (round2, dbs2) = testContestSelection(2, round1)
        val (round3, dbs3) = testContestSelection(3, round2)
        println()
        println("round 1 ${round1.size} targeted contests $dbs1 samples" )
        println("round 2 ${round2.size} targeted contests $dbs2 samples")
        println("round 3 ${round3.size} targeted contests $dbs3 samples")
    }

    fun testContestSelection(round:Int, prev: Map<String, ContestSelection>): Pair<Map<String, ContestSelection>, Int> {
        val filename = roundSelection(round)
        val mcs: Map<String, ContestSelection> = ContestSelection.readFromFile(filename)
        val dbSet = mutableSetOf<Int>()

        println()
        println(filename)
        println("${ContestSelection.showHeader}, new")

        mcs.values.forEach {
            val prevSize = prev[it.contest_name]?.dbList?.size ?: 0
            val diff = it.dbList.size - prevSize
            println("${it.show()}, $diff")
            it.dbList.forEach {
                dbSet.add(it)
            }
        }
        return Pair(mcs, dbSet.size)
    }

    @Test
    fun testMakeCountyStrata() {
        val strata = makeCountyStrata(Statewide2026General())
        println("\nCounty Strata")
        strata.forEach{ println(it) }
        val stateTotal = strata.sumOf { it.stateMvrs }
        val countyTotal = strata.sumOf { it.countyMvrs }
        println("stateTotal = $stateTotal countyTotal = $countyTotal total = ${stateTotal + countyTotal}")
    }

}