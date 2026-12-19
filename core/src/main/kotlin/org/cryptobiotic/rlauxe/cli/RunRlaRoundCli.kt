package org.cryptobiotic.rlauxe.cli

import com.github.michaelbull.result.Result
import kotlinx.cli.ArgParser
import kotlinx.cli.ArgType
import kotlinx.cli.required
import kotlinx.cli.default
import org.cryptobiotic.rlauxe.workflow.AuditRoundIF
import org.cryptobiotic.rlauxe.workflow.runRoundAgain
import org.cryptobiotic.rlauxe.workflow.runRound
import org.cryptobiotic.rlauxe.workflow.startFirstRound
import org.cryptobiotic.rlauxe.util.OnlyTask
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.ErrorMessages
import kotlin.String

/** Run first estimate round of an election that has already been created and auditConfig exists. */
object StartAuditFirstRoundCli {

    @JvmStatic
    fun main(args: Array<String>) {
        val parser = ArgParser("StartFirstRound")
        val inputDir by parser.option(
            ArgType.String,
            shortName = "in",
            description = "Directory containing input election record"
        ).required()
        val onlyTask by parser.option(
            ArgType.String,
            shortName = "estTaskName",
            description = "run only this estimate task"
        )

        try {
            parser.parse(args)
            val result: Result<AuditRoundIF, ErrorMessages> = startFirstRound(inputDir, OnlyTask.parse(onlyTask))
            if (result.isErr) println(result)
        } catch (t: Throwable) {
            println(t.message)
        }
    }
}
/*
java -classpath cases/build/libs/rlauxe-cases-0.10.1.0-uber.jar org.cryptobiotic.rlauxe.cli.StartAuditFirstRoundCli \
    -in "/home/stormy/datadrive/rla/cases/ga/ga2026"
*/

/** Run one round of a PersistentAudit that has already been started. */
object RunRlaRoundCli {

    @JvmStatic
    fun main(args: Array<String>) {
        val parser = ArgParser("RunRound")
        val inputDir by parser.option(
            ArgType.String,
            shortName = "in",
            description = "Directory containing input election record"
        ).required()
        val onlyTask by parser.option(
            ArgType.String,
            shortName = "estTaskName",
            description = "run only this estimate task"
        )
        val quiet by parser.option(
            ArgType.Boolean,
            shortName = "quiet",
            description = "dont show progress messages"
        ).default(false)
        val auditorMaxNewMvrs by parser.option(
            ArgType.Int,
            shortName = "maxMvrs",
            description = "maximum number of new samples for this round"
        )

        try {
            parser.parse(args)
            runRound(inputDir, OnlyTask.parse(onlyTask), auditorMaxNewMvrs)
        } catch (t: Throwable) {
            println(t.message)
        }
    }
}

object RunRoundAgainCli {

    @JvmStatic
    fun main(args: Array<String>) {
        val parser = ArgParser("RunAudit")
        val topdir by parser.option(
            ArgType.String,
            shortName = "topdir",
            description = "Directory containing input election record"
        ).required()
        val roundIdx by parser.option(
            ArgType.Int,
            shortName = "round",
            description = "workflow round index, last = -1"
        ).default(1)
        val contest by parser.option(
            ArgType.Int,
            shortName = "contest",
            description = "contest id"
        ).default(1)
        val contestName by parser.option(
            ArgType.String,
            shortName = "contestName",
            description = "contest name"
        )
        val assertionWinLose by parser.option(
            ArgType.String,
            shortName = "assertion",
            description = "assertion win/lose"
        ).default("first")

        try {
            parser.parse(args)

            val auditRecord = AuditRecord.read(topdir)
            if (auditRecord == null) {
                println("auditRecord not found at $topdir")
                return
            }
            val auditRound = if (roundIdx == -1) auditRecord.rounds.last() else auditRecord.rounds.find { it.roundIdx == roundIdx }
            if (auditRound == null) {
                println("AuditRound roundIdx $roundIdx not found at $topdir")
                return
            }
            val contestRound = if (contestName != null) auditRound.contestRounds.find { it.name == contestName }
                               else auditRound.contestRounds.find { it.id == contest }
            if (contestRound == null) {
                if (contestName != null) println("contestRound with contest name = $contestName not found")
                else println("contestRound with contest id = $contest not found")
                return
            }
            val assertionRound = if (assertionWinLose == "first") contestRound.assertionRounds.first() else {
                contestRound.assertionRounds.find { it.assertion.assorter.winLose().contains(assertionWinLose) }
            }
            if (assertionRound == null) {
                println("assertionRound with assertion.assorter.winLose() containing '$assertionWinLose' not found")
                return
            }
            if (assertionRound.auditResult == null) {
                println("assertionRound.auditResult is null")
                return
            }

            val result = runRoundAgain(topdir, contestRound, assertionRound)
            println(result)
        } catch (t: Throwable) {
            println(t.message)
        }
    }
}
