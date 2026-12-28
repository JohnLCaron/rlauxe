package org.cryptobiotic.rlauxe.persist.csv

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.persist.validateOutputDirOfFile
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.ErrorMessages
import org.cryptobiotic.rlauxe.util.ZipReader
import org.cryptobiotic.rlauxe.util.emptyCloseableIterator
import java.io.*
import java.nio.file.Files
import kotlin.io.path.Path

private val logger = KotlinLogging.logger("CardCsv")

val ManifestCardHeader = "county, id, location, styleId, phantom, cvrContests, candidates0, candidates1, ...\n"

fun writeManifestCardCsv(card: ManifestCard) = buildString {
    append("${card.county}, ${card.id}, ${card.location}, ${card.styleId}, ")
    append("${if(card.phantom) "yes," else ","} ")
    if (card.votes() != null) {
        val votes = card.votes()!!
        val contests = votes.map { it.key }.toIntArray()
        val candidates = votes.map { it.value }
        append("${contests.joinToString(" ")}, ")
        candidates.forEach { append("${it.joinToString(" ")}, ") }
    }
    appendLine()
}

fun writeManifestCardCsvFile(cards: List<ManifestCard>, outputFilename: String): ErrorMessages {
    val errs = validateOutputDirOfFile(outputFilename)
    if (errs.hasErrors()) return errs

    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    writer.write(ManifestCardHeader)
    cards.forEach {
        writer.write(writeManifestCardCsv(it))
    }
    writer.close()
    return errs
}

fun writeManifestCardCsvFile(cards: CloseableIterator<ManifestCard>, outputFilename: String): ErrorMessages {
    val errs = validateOutputDirOfFile(outputFilename)
    if (errs.hasErrors()) return errs

    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    writer.write(ManifestCardHeader)
    var count = 0
    cards.use { cardIter ->
        while (cardIter.hasNext()) {
            writer.write(writeManifestCardCsv(cardIter.next()))
            count++
        }
    }
    writer.close()
    return errs
}

class ManifestCardCsvWriter(outputFilename: String) {
    val writer: OutputStreamWriter = FileOutputStream(outputFilename).writer()
    var countCards = 0
    init {
        writer.write(ManifestCardHeader)
    }

    fun write(cards: List<ManifestCard>) {
        cards.forEach {
            writer.write(writeManifestCardCsv(it))
        }
        countCards += cards.size
    }

    fun close() {
        writer.close()
    }
}

////////////////////////////////////////////////////////////

fun readManifestCardCsv(line: String): ManifestCard {
    val tokens = line.split(",")
    val ttokens = tokens.map { it.trim() }

    try {
        var idx = 0
        val county = ttokens[idx++].trim()
        val id = ttokens[idx++].trim()
        val location = ttokens[idx++].trim()
        val styleId = ttokens[idx++].trim().toInt()
        val phantom = ttokens[idx++].trim() == "yes"

        // if clca, list of actual contests and their votes
        if (idx < ttokens.size - 1) {
            val contestsStr = ttokens[idx++].trim()
            val contestsTokenTrimmed = contestsStr.split(" ").map { it.trim() }

            val contestIds = mutableListOf<Int>()
            contestsTokenTrimmed.forEach { tok ->
                if (tok.isNotEmpty()) contestIds.add(tok.toInt())
            }

            val candidates = mutableListOf<Int>()
            val contestStarts = mutableListOf<Int>()
            var start = 0

            contestIds.forEach {
                contestStarts.add(start)
                val vtokens = ttokens[idx++]
                val cands: List<Int> =
                    if (vtokens.isEmpty()) emptyList()
                    else vtokens.split(" ").map { it.trim().toInt() }
                candidates.addAll(cands)
                start += cands.size
            }
            return ManifestCard(county, id, location, styleId, phantom,
                contestIds.toIntArray(), contestStarts.toIntArray(), candidates.toIntArray(),
            )
        }
        return ManifestCard(county, id, location, styleId, phantom,
            intArrayOf(), intArrayOf(), intArrayOf())

    } catch (e: Throwable) {
        logger.error(e) { "Error while reading $line tokens=$tokens" }
        throw e
    }
}


fun readManifestCards(csvFile: String, transform: (ManifestCard) -> ManifestCard): CloseableIterator<ManifestCard> {
    val useFilename: String = if (Files.exists(Path(csvFile))) csvFile
    else if (Files.exists(Path("$csvFile.zip"))) "$csvFile.zip" // TODO unzip
    else {
        println("readAndMergeCards $csvFile or $csvFile.zip does not exist")
        return emptyCloseableIterator()
    }

    // TODO time with and without zip
    return if (useFilename.endsWith(".zip")) {
        val reader = ZipReader(useFilename)
        val input = reader.inputStream()
        ManifestCardStreamTransform(input, 8192, transform)
    } else {
        ManifestCardStreamTransform(File(useFilename).inputStream(), 8192, transform)
    }
}

class ManifestCardStreamTransform(input: InputStream, bufferSize: Int, val transform: (ManifestCard) -> ManifestCard): CloseableIterator<ManifestCard> {
    val reader = BufferedReader(InputStreamReader(input),bufferSize)
    var nextLine: String? = null
    var countLines  = 0

    init {
        reader.readLine() // get rid of header line
    }

    override fun hasNext() : Boolean {
        if (nextLine == null) {
            countLines++
            nextLine = reader.readLine()
        }
        return nextLine != null
    }

    override fun next(): ManifestCard {
        if (!hasNext()) throw NoSuchElementException()
        val inputCard: ManifestCard =  readManifestCardCsv(nextLine!!)
        nextLine = null
        return transform(inputCard)
    }

    override fun close() {
        reader.close()
    }
}




