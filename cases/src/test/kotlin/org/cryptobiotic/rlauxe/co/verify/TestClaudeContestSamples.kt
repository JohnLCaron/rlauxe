package org.cryptobiotic.rlauxe.co.verify

import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.auditcenter.ContestSamples
import org.cryptobiotic.rlauxe.co.election.*
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.roundUp
import org.cryptobiotic.rlauxe.util.sfn
import org.cryptobiotic.rlauxe.util.trunc
import org.cryptobiotic.rlauxe.workflow.ContestRound
import kotlin.test.assertEquals
import java.lang.Math.pow
import kotlin.test.Test

// targetedContests.csv
// compare targetedContests with tabulateCounty.csv
// compare targetedContests with contestRound, eg round_1/contest.csv

class TestClaudeContestSamples {

    @Test
    fun readContestSamples() {
        val input: ElectionInput = Co2020G()

        val filename = "/home/joncifer/IdeaProjects/rlauxe/cases/src/test/data/corla2020/2020-general.csv"
        val contestSamples: List<ContestSamples> = ContestSamples.readFromFile(filename)
        println("read ${contestSamples.size} contestSamples")

        var count = 0
        contestSamples.forEach {
            val match = input.matchCanonicalContest(it.contest) != null
            if (!match)
                println(" $match $it")
            else count++
        }
        val ccSet = input.canonicalContests().keys
        println("matched $count contests out of ${ccSet.size}")

        val contestSampleSet = contestSamples.map { it.contest }.toSet()
        val missing = ccSet - contestSampleSet

        println("\nmissing cc (${missing.size})")
        missing.forEach { println("  $it")}

        val auditRecord = AuditRecord.read("$cases/corla/2020")!!
        val auditContests = auditRecord.contests.map { it.name }.toSet()
        val missing2 = contestSampleSet - auditContests

        println("\nauditContests missing from  contestSampleSet (${missing2.size})")
        missing2.forEach { println("  $it")}

        val contestRounds = auditRecord.rounds.first().contestRounds
        println("\ncontestSampleSet missing from  auditContests")
        var count2 = 0
        contestRounds.sortedBy{ it.name }.forEach {
            if (!contestSampleSet.contains(it.name)) {
                println("  ${it.status}: ${it.name} ")
                count2++
            }
        }
        println("missing $count2 out of ${contestRounds.size}")
    }

    @Test
    fun readCompareRisk() {
        val input: ElectionInput = Co2020G()

        //  (1 - diluted margin / (2 x 1.03905)) ^ samples

        val filename = "/home/joncifer/IdeaProjects/rlauxe/cases/src/test/data/corla2020/2020-general.csv"
        val contestSamples = ContestSamples.readFromFile(filename).associateBy { it.contest }
        println("read ${contestSamples.size} contestSamples")
        /* contestSamples.values.forEach {
            val check = pow((1.0 - it.diluted_margin / (2 * 1.03905)), it.samples)
            if (!doubleIsClose(check, it.risk_clean, .01))
                println("${it.diluted_margin} ${it.samples} $check ${it.risk_clean}")
        } */

        val auditRecord = AuditRecord.read("$cases/corla/2020")!! as AuditRecord
        // val auditContests = auditRecord.contestRounds()

        val contestRounds = auditRecord.rounds.first().contestRounds
        println("\ncontestRounds round 1 has ${contestRounds.size} contests")

        println("\ntargeted, status, rlauxe, claude, diff, riskLimit, rlauxe,   claude, diff:   contest name (id)")
        var missed = 0
        contestRounds.sortedBy{ it.name }.filter{ it.targeted }.forEach {
            val sample = contestSamples[it.name]
            if (sample != null) {
                showContest(auditRecord, it, sample)
            } else {
                missed++
            }
        }
        println()
        println("\ntargeted, status, rlauxe, claude, diff, riskLimit, rlauxe,   claude, diff:   contest name (id)")
        contestRounds.sortedBy{ it.name }.filter{ !it.targeted }.forEach {
            val sample = contestSamples[it.name]
            if (sample != null) {
                showContest(auditRecord, it, sample)
            } else missed++
        }
        println("\nmissed $missed out of ${contestRounds.size}")
        println("\ntargeted, status, rlauxe, claude, diff, riskLimit, rlauxe,   claude, diff:   contest name (id)")
    }

    fun showContest(auditRecord: AuditRecord, round: ContestRound, sample: ContestSamples) {
        val risk = auditRecord.contestMeasuredRisk(round.contestUA) ?: 1.0
        val riskLimit = if (sample.risk_limit == null) "missing" else "  ${dfn(sample.risk_limit, 3)}"
        print("${sfn(sample.targeted,3)}, ${trunc(round.status.name, 10)}, ")
        print("${nfn(roundUp(sample.samples), 4)},  ${nfn(roundUp(round.haveSampleSize - sample.samples), 3)},")
        print("  $riskLimit,   ${dfn(risk, 3)},    ${dfn(sample.risk_clean, 3)}, ${dfn(risk - sample.risk_clean, 4)}")
        println(":   ${round.name} (${round.id}) ")

    }
}