package org.cryptobiotic.rlauxe.persist.csv

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.ContestTabulationIF
import java.io.*
import kotlin.text.isEmpty
import kotlin.text.split

private val logger = KotlinLogging.logger("ContestTabulationCsv")

// class ContestTabulation(
//    val contestId: Int,
//    voteForNin: Int, //
//    val isIrv: Boolean,
//    val candidateIds: List<Int>
//) {
//    val voteForN = if (isIrv) 1 else voteForNin
//    val candidateIdToIdx by lazy { candidateIds.mapIndexed { idx, id -> Pair(id, idx) }.toMap() }
//
//    val votes = mutableMapOf<Int, Int>() // cand -> votes
//    val irvVotes = VoteConsolidator() // candidate indexes
//    val notfound = mutableMapOf<Int, Int>() // candidate -> nvotes; track candidates on the cvr but not in the contestInfo, for debugging
//
//    var ncardsTabulated = 0 // total cards added to the tabulation
//    var novote = 0  // how many cards had no vote for this contest?
//    var undervotes = 0  // how many undervotes = voteForN - nvotes
//    var overvotes = 0  // how many overvotes = (voteForN < cands.size)
//    var nphantoms = 0  // how many phantoms

val ContestTabulationHeader = "contestId, voteForN, cands, ncards, novote, undervotes, overvotes, nphantoms, isIrv, cand:count ... \n"

fun writeContestTabulationCsv(tab: ContestTabulation) = buildString {
    append("${tab.contestId}, ${tab.voteForN}, ${tab.candidateIds.joinToString(" ")}, ${tab.ncards()}, ${tab.novote}, ")
    append("${tab.undervotes()}, ${tab.overvotes}, ${tab.nphantoms}, ${if (tab.isIrv) "yes" else ""}, ")

    if (tab.isIrv) {
        tab.irvVotes.votes().forEach { (votes, count) -> append("${votes.joinToString(" ")}:$count, ") }
    } else {
        tab.votes.forEach { (cand, vote) -> append("$cand:$vote, ") }
    }
    appendLine()
}

fun writeContestTabulationIF(tab: ContestTabulationIF) = buildString {
    append("${tab.contestId}, ${tab.voteForN}, ${tab.candidateIds.joinToString(" ")}, ${tab.ncards()}, 0, ")
    append("${tab.undervotes()}, 0, 0, ${if (tab.isIrv) "yes" else ""}, ")

    if (tab.isIrv) {
        tab.irvVotes.votes().forEach { (votes, count) -> append("${votes.joinToString(" ")}:$count, ") }
    } else {
        tab.votes.forEach { (cand, vote) -> append("$cand:$vote, ") }
    }
    appendLine()
}

fun writeContestTabulationCsvFile(tabs: List<ContestTabulation>, outputFilename: String) {
    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    writer.write(ContestTabulationHeader)
    tabs.forEach {
        writer.write(writeContestTabulationCsv(it))
    }
    writer.close()
}

////////////////////////////////////////////////////////////////////////////

fun readContestTabulationCsv(ttokens: List<String>): ContestTabulation {
    try {
        var idx = 0
        val contestId = ttokens[idx++].toInt()
        val voteForN = ttokens[idx++].toInt()
        val candsToken = ttokens[idx++]
        val ncards = ttokens[idx++].toInt()
        val novote = ttokens[idx++].toInt()
        val undervotes = ttokens[idx++].toInt()
        val overvotes = ttokens[idx++].toInt()
        val nphantoms = ttokens[idx++].toInt()
        val isIrv = ttokens[idx++] == "yes"

        val candidateIds = if (!isIrv) emptyList() else {
            candsToken.split(" ").map { it.trim().toInt() }
        }

        val tab = ContestTabulation(contestId, voteForN, isIrv, candidateIds)
        tab.ncardsTabulated = ncards
        tab.novote = novote
        tab.undervotes = undervotes
        tab.overvotes = overvotes
        tab.nphantoms = nphantoms

        if (!isIrv) {
            val votes = mutableMapOf<Int, Int>()
            while (idx < ttokens.size) {
                val tokens = ttokens[idx]
                if (tokens.isEmpty()) break
                val vtokens = tokens.split(":")
                val cand = vtokens[0].toInt()
                val vote = vtokens[1].toInt()
                votes[cand] = vote
                idx++
            }
            tab.votes.putAll(votes)

        } else {
            val vc = tab.irvVotes
            while (idx < ttokens.size) {
                val tokens = ttokens[idx]
                if (tokens.isEmpty()) break
                val vtokens = tokens.split(":")
                val candsToken = vtokens[0] // .remove("[]")
                val candArray =
                    if (candsToken.isEmpty()) intArrayOf() else candsToken.split(" ").map { it.trim().toInt() }
                        .toIntArray()
                val count = vtokens[1].toInt()
                vc.addVotes(candArray, count)
                idx++
            }
            tab.irvVotes
        }

        return tab
    } catch (e: Exception) {
        throw e
    }
}

fun readContestTabulationCsv(line: String): ContestTabulation {
    val tokens = line.split(",")
    val ttokens = tokens.map { it.trim() }
    return(readContestTabulationCsv(ttokens))
}

fun readContestTabulationCsvFile(filename: String): List<ContestTabulation> {
    val reader: BufferedReader = File(filename).bufferedReader()
    reader.readLine() // get rid of header line

    val cards = mutableListOf<ContestTabulation>()
    while (true) {
        val line = reader.readLine() ?: break
        cards.add(readContestTabulationCsv(line))
    }
    reader.close()
    return cards
}



