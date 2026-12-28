package org.cryptobiotic.rlauxe.co.cvr

import io.github.oshai.kotlinlogging.KotlinLogging
import org.apache.commons.csv.CSVRecord
import org.cryptobiotic.rlauxe.core.AuditableCard
import org.cryptobiotic.rlauxe.core.CardStyle
import org.cryptobiotic.rlauxe.core.ManifestCard

// votedFor - list of candidate ids voted for, means candidate got 1 vote
// note that these contestIds and candIds are internal to this file, and must be cross referenced
// with canonical contest/candidate name
// they will match the internal CardStyles and Redacted Groups
data class ContestVotes(val contestId: Int, val votedFor: List<Int>) {
    // we want map of candidate ids to votes;  cant use for IRV
    fun candVotes(): Map<Int, Int> =
        votedFor.map { Pair(it, 1) }.toMap()
}

// CvrNumber,TabulatorNum,BatchId,RecordId,ImprintedId,PrecinctPortion,BallotType
data class CvrRow(
    val headerCols: List<String>, // first schema.nheaders
    val cvrNumber: Int,
    val tabulatorNum: Int,
    val batchId: String,
    val recordId: Int,
    val imprintedId: String,      // format strings with ="value"
    val ballotType: String,       // might have to generate this ourselves?
    val precinctPortion: String?, // optional
) {
    // equivilent to Map<contestId, IntArray>, where candId =
    var contestVotes = mutableListOf<ContestVotes>() // equivilent to Map<contestId, IntArray>

    fun contests() = contestVotes.map { it.contestId }.sorted().toSet()

    fun votes() = contestVotes.associate { it.contestId to it.votedFor.toIntArray() }

    fun voteFor(contest: Int): ContestVotes? = contestVotes.find { it.contestId == contest }

    fun candVote(contestId: Int, candId: Int): Int? {
        val contestVote = contestVotes.find{ it.contestId == contestId}
        if (contestVote == null) return null
        return if (contestVote.candVotes().contains(candId)) 1 else 0
    }

    // TODO test
    fun addVotes2(schema: CvrSchema, line: CSVRecord, lineno: Int): CvrRow {
        schema.contests.forEach { contest ->
            if (line.get(contest.startCol).trim().isNotEmpty()) { // assume all candidates are non blank, or none
                if (contest.isIRV) {
                    // cvr.raw = makeRaw(line, useContest.startCol, useContest.ncols)
                    val candVotes = makeIrvVotes(schema, line, lineno, contest)
                    contestVotes.add(ContestVotes(contest.contestIdx, candVotes))
                } else {
                    val candVotes = makeRegularVotes(schema, line, lineno, contest)
                    contestVotes.add(ContestVotes(contest.contestIdx, candVotes))
                }
            }
        }
        return this
    }

    fun addVotes(schema: CvrSchema, line: CSVRecord, lineno: Int): CvrRow {
        var colidx = schema.nheaders // skip over the first n columns
        while (colidx < line.size()) {
            if (line.get(colidx).isNotEmpty()) {
                val useContest = schema.getContestAt(colidx)
                if (useContest.isIRV) {
                    // cvr.raw = makeRaw(line, useContest.startCol, useContest.ncols)
                    val candVotes = makeIrvVotes(schema, line, lineno, useContest)
                    contestVotes.add(ContestVotes(useContest.contestIdx, candVotes))
                } else {
                    val candVotes = makeRegularVotes(schema, line, lineno, useContest)
                    contestVotes.add(ContestVotes(useContest.contestIdx, candVotes))
                }
                colidx += useContest.ncols
            } else {
                colidx++
            }
        }
        return this
    }

    // TODO test
    fun findNonNull2(schema: CvrSchema, line: CSVRecord, lineno: Int): Boolean {
        var nonNull = false

        schema.contests.forEach { contest ->
            if (line.get(contest.startCol).trim().isNotEmpty()) { // assume all candidates are non blank, or none
                nonNull = true
                // record that the contest was non-null on this redacted row
                contestVotes.add(ContestVotes(contest.contestIdx, emptyList()))
            }
        }
        return nonNull
    }

    // for Redaction - find which columns are non blank
    fun findNonNull(schema: CvrSchema, line: CSVRecord): Boolean {
        var nonNull = false
        var colidx = schema.nheaders + 1 // skip over the first n columns, plus one for the first vote column
        while (colidx < line.size()) {
            if (line.get(colidx).isNotEmpty()) {
                val useContest = schema.getContestAt(colidx)
                nonNull = true
                // record that the contest was non-null on this redacted row
                contestVotes.add(ContestVotes(useContest.contestIdx, emptyList()))
                if (useContest.contestIdx+1 == schema.contests.size) break
                colidx = schema.contests[useContest.contestIdx+1].startCol // skip to next contest
            } else {
                colidx++
            }
        }
        return nonNull
    }

    // assume a vote is 0 or 1
    // return list of candidates voted for; the candidates are numbered within this contest
    fun makeRegularVotes(schema: CvrSchema, line: CSVRecord, lineno: Int, schemaContest: SchemaContestInfo): List<Int> {
        val votes = mutableListOf<Int>()
        schema.columnsFor(schemaContest).forEachIndexed { idx, colInfo ->
        //for (idx in 0 until schemaContest.ncols) { // so i in [0..ncands)
            //val colno = schemaContest.startCol + idx
            if (!schema.writeIns.contains(colInfo.colIdx)) { // dont record write-ins
                try {
                    val colValueS = line.get(colInfo.colIdx)
                    val colValue = colValueS.toInt()
                    if (colValue > 0) votes.add(idx)
                } catch (e: Exception) {
                    logger.warn {
                        "Exception '${e.message}' at col ${colInfo.colIdx} (${line.get(colInfo.colIdx)}) line $lineno; maybe didnt catch the redacted line; " +
                                "\nfilename=${schema.inputSource}\n       $line" }
                    val wtf = schema.columnsFor(schemaContest)
                    return emptyList()
                }
            }
        }
        return votes
    }

    //                             exportContest.startCol, start
    //                            exportContest.ncols, count
    //                            exportContest.nchoices, ncands
    fun makeIrvVotes(schema: CvrSchema, line: CSVRecord, lineno: Int, exportContest: SchemaContestInfo): List<Int> {
        val raw = mutableListOf<Int>()
        for (i in 0 until exportContest.ncols) {
            raw.add(line.get(exportContest.startCol + i).toInt())
        }
        val cands = mutableListOf<IntArray>()
        for (cand in 0 until exportContest.nchoices) {
            val candArray = IntArray(exportContest.nchoices) { i -> raw[cand + exportContest.nchoices * i] }
            cands.add(candArray)
        }
        val ranked = mutableListOf<Int>()
        for (rank in 0 until exportContest.nchoices) {
            for (cand in 0 until exportContest.nchoices) {
                if (cands[cand][rank] == 1) ranked.add(cand)
            }
        }
        return ranked
    }

    fun show() = buildString {
        append("$cvrNumber, ")
        append("$tabulatorNum, ")
        append("$batchId, ")
        append("$recordId, ")
        append("$imprintedId, ")
        append("$precinctPortion, ")
        append("$ballotType, ")
        contestVotes.forEach {
            append("${it.contestId}: ${it.votedFor.joinToString(",")}, ")
        }
    }

    fun tableRow() = buildString {
        append("|")
        append("$cvrNumber| ")
        append("$tabulatorNum| ")
        append("$batchId| ")
        append("$recordId| ")
        append("$imprintedId| ")
        append("$precinctPortion| ")
        append("$ballotType| ")
        contestVotes.forEach { (contestId, votedFor) ->
            if (votedFor.size == 1)
                append(" $contestId:${votedFor[0]},") // remove the bracket
            else
                append(" $contestId:${votedFor},") //show bracket for 0 or > 1
        }
        append("|")
    }

    fun testImprintedIdFormat(): Boolean {
        return imprintedId == "${tabulatorNum}-${batchId}-${recordId}"
    }

    /* use CorlaCvrConverter when mapping to corla canonical contests
    fun convertToCard(county: String): AuditableCard {
        val votes = this.contestVotes.map { cv -> Pair(cv.contestId, cv.votedFor.toIntArray()) }.toMap()
        // location comes from Manifest
        return AuditableCard.fromVotes(this.imprintedId, county, "", 0, 0L, false, styleId = CardStyle.fromCvrStyle.countyId().second,
            votes=votes)
    }

    fun convertToMCard(county: String): ManifestCard {
        val votes = this.contestVotes.map { cv -> Pair(cv.contestId, cv.votedFor.toIntArray()) }.toMap()
        return ManifestCard.fromVotes(county=county, this.imprintedId, "", styleId = CardStyle.fromCvrStyle.countyId().second, phantom=false, votes=votes)
    } */

    companion object {
        val tableHeader = "|cvrNumber|tabulatorNum|batchId|recordId|imprintedId|ballotType|precinctPortion|contest:votes|\n" +
            "|---|---|---|---|---|---|---|---|"
        val header = "cvrNumber, tabulatorNum, batchId, recordId, imprintedId, ballotType, contest:votes"
        private val logger = KotlinLogging.logger("CvrRow")
    }
}