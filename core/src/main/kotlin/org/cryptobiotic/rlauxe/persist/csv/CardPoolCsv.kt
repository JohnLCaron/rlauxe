package org.cryptobiotic.rlauxe.persist.csv

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.audit.CardPoolIF
import org.cryptobiotic.rlauxe.util.ContestTabulation
import java.io.*

private val logger = KotlinLogging.logger("CardPoolCsv")

// data class CardPool(
//    override val poolName: String,
//    override val poolId: Int,
//    val hasExactContests: Boolean,
//    val infos: Map<Int, ContestInfo>,
//    val contestTabs: Map<Int, ContestTabulation>,  // contestId -> ContestTabulation
//    val totalCards: Int,
//): CardPoolIF {

val CardPoolHeader = "county, poolId, poolName, hasExactContests, totalCards, contestId, voteForN, cands, ncards, novote, undervotes, overvotes, nphantoms, isIrv, votes:count ... \n"

fun writeCardPoolCsv(pool: CardPoolIF) = buildString {
    append("${pool.id().first}, ${pool.poolId}, ${pool.poolName}, ${pool.hasExactContests()}, ${pool.ncards()}, ")
    pool.possibleContests().forEachIndexed { index, contestId ->
        if (index > 0) { append("${pool.id().first},${pool.poolId},,,, ") }
        val tab = pool.contestTab(contestId)!!
        if (tab is ContestTabulation)
            append(writeContestTabulationCsv(tab))
        else
            append(writeContestTabulationIF(tab))
    }
}

fun writeCardPoolCsvFile(pool: List<CardPoolIF>, outputFilename: String) {
    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    writer.write(CardPoolHeader)
    pool.forEach {
        writer.write(writeCardPoolCsv(it))
    }
    writer.close()
}

fun readCardPoolCsv(line: String, infos: Map<Int, ContestInfo>): CardPoolBuilder {
    val tokens = line.split(",")
    val ttokens = tokens.map { it.trim() }

    // var popId : String? = null
    // var pcontests = intArrayOf()

    var idx = 0
    val county = ttokens[idx++].trim()
    val poolId = ttokens[idx++].trim().toInt()
    val poolName = ttokens[idx++].trim()
    val hasExactContests = ttokens[idx++].trim() == "true"

    val totalCards = ttokens[idx].trim().toInt()
    return CardPoolBuilder(county, poolName, poolId, hasExactContests, infos, totalCards)
}

fun readCardPoolContinuation(line: String, current: CardPoolBuilder): Boolean {
    val tokens = line.split(",")
    val ttokens = tokens.map { it.trim() }

    var idx = 0
    val county = ttokens[idx++].trim()
    val poolId = ttokens[idx++].trim().toInt()
    if (county != current.county || poolId != current.poolId) return false
    idx += 3

    val tab = readContestTabulationCsv(ttokens.subList(idx, ttokens.size))
    current.contestTabs[tab.contestId] = tab

    return true
}

fun readCardPoolCsvFile(filename: String, infos: Map<Int, ContestInfo>): List<CardPool> {
    val pools = mutableListOf<CardPool>()
    try {
        val reader: BufferedReader = File(filename).bufferedReader()
        reader.readLine() // get rid of header line

        var line = reader.readLine()
        var currentBuilder: CardPoolBuilder?

        outerLoop@
        while (true) {
            currentBuilder = readCardPoolCsv(line, infos)
            // read more contestTabs for current pool
            while (readCardPoolContinuation(line, currentBuilder)) {
                line = reader.readLine() ?: break@outerLoop
            }
            pools.add(currentBuilder.build())
        }
        pools.add(currentBuilder.build())

        reader.close()
    } catch (e:Throwable) {
        logger.error(e) { "error reading $filename" }
    }
    return pools
}

class CardPoolBuilder(
    val county: String,
    val poolName: String,
    val poolId: Int,
    val hasExactContests: Boolean,
    val infos: Map<Int, ContestInfo>,
    val totalCards: Int,
) {
    val contestTabs = mutableMapOf<Int, ContestTabulation>()

    fun build() = CardPool(county, poolName, poolId, hasExactContests, contestTabs, totalCards)
}

