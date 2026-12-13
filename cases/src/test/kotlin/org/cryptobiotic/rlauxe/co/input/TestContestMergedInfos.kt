package org.cryptobiotic.rlauxe.co.input

import org.cryptobiotic.rlauxe.co.auditcenter.ContestProgress
import org.cryptobiotic.rlauxe.co.auditcenter.ContestSelection
import org.cryptobiotic.rlauxe.co.auditcenter.MvrComparison
import org.cryptobiotic.rlauxe.co.auditcenter.ResultsReport
import org.cryptobiotic.rlauxe.co.corla.CorlaPrng
import org.cryptobiotic.rlauxe.corlaInput.Statewide2024General
import org.cryptobiotic.rlauxe.corlaInput.Statewide2025Coordinated
import org.cryptobiotic.rlauxe.corlaInput.Statewide2026General
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.corlaInput.statewideInputs
import kotlin.test.Test
import kotlin.test.assertEquals

class TestContestMergedInfos {
    val testInput = Statewide2024General()

    @Test
    fun testOneNames() {
        testContestNames(testInput)
    }

    @Test
    fun testAllNames() {
        statewideInputs.forEach {
            testContestNames(it)
        }
    }

    fun testContestNames(stateInput: StatewideInput) {
        var fail = false
        println("\nStateInput = ${stateInput.name()}")

        /*
        if (stateInput.targetContestsFile != null) {
            val targetContests: Map<String, TargetContest> =
                TargetContest.readFromFile(stateInput.targetContestsFile!!).associateBy { it.contestName }

            println("  TargetContest")
            targetContests.entries.forEach { entry ->
                val cc = stateInput.matchCanonicalContest(entry.value.countyName, entry.key)
                if (null == cc) {
                    stateInput.matchCanonicalContest(entry.value.countyName, entry.key)
                    println("no canon for target contest ${entry.key}")
                    //fail = true
                }
            }
        } */

        val rounds: Map<String, ContestProgress> = ContestProgress.readFromFile(stateInput.contestProgressFile(), stateInput).associateBy { it.contest_name }
        println("  ContestRound")
        rounds.entries.forEach { entry ->
            if (null == stateInput.matchCanonicalContest(entry.key)) {
                println("no canon for rounds contest ${entry.key}")
                fail = true
            }
        }

        println("  ResultsReport")
        val results = if (stateInput.resultsReportFile() != null) ResultsReport.readFromFile(stateInput.resultsReportFile()!!) else null
        if (results != null) {
            results.entries.forEach { entry ->
                if (null == stateInput.matchCanonicalContest(entry.key)) {
                    println("no canon for results report ${entry.key}")
                    fail = true
                }
            }
        }

        println("  ContestSelection")
        val selected: Map<String, ContestSelection> = ContestSelection.readFromFile(stateInput.contestSelectionFile())
        selected.entries.forEach { entry ->
            if (null == stateInput.matchCanonicalContest(entry.key)) {
                println("no canon for selected contest ${entry.key}")
                fail = true
            }
        }

        println("  MvrComparison") // test the contest names in the comparison file
        val lines: List<MvrComparison> = MvrComparison.readFromFile(stateInput.mvrComparisonFile())
        val mvrsByContest: Map<String, Map<String, List<MvrComparison>>>  = MvrComparison.mvrByContestAndCounties(lines)   // contest -> county -> lines
        mvrsByContest.keys.forEach { key ->
            if (null == stateInput.matchCanonicalContest(key)) {
                println("no canon for mvrs contest ${key}")
                fail = true
            }
        }

        // if (fail) throw RuntimeException("Failed")
    }

}