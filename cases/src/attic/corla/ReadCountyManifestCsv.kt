package org.cryptobiotic.rlauxe.auditcenter

import io.github.oshai.kotlinlogging.KotlinLogging
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.apache.commons.csv.CSVRecord
import org.cryptobiotic.rlauxe.co.auditcenter.ManifestBatch
import org.cryptobiotic.rlauxe.co.election.defaultCharset
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import kotlin.io.path.Path
import kotlin.io.path.listDirectoryEntries

// County,Tabulator ID,Batch #,# of Ballots Cards,Location
//Morgan,102,1,50,Box 1
//Morgan,102,2,50,Box 1
//Morgan,102,3,13,Box 1
//Morgan,102,4,50,Box 1
//Morgan,102,5,50,Box 1
//Morgan,102,6,50,Box 1
// ...

private val logger = KotlinLogging.logger("ReadCountyManifestCsv")

// used all over
fun readCountyManifestCsv(filename: String): List<ManifestBatch> {
    val file = File(filename)
    if (!Files.exists(Path(filename)))
        print("")

    val parser = CSVParser.parse(file, defaultCharset, CSVFormat.DEFAULT) // TODO charset
    val records = parser.iterator()

    // we expect the first line to be the headers
    val headerRecord = records.next()
    val header = headerRecord.toList().joinToString(", ")
    // println("readContestComparisonCsv from $filename")

    val batches = mutableListOf<ManifestBatch>()
    var count = 0
    var line: CSVRecord? = null
    try {
        while (records.hasNext()) {
            line = records.next()!!
            val line = ManifestBatch(
                line.get(0).trim(),
                line.get(1).trim().toInt(),
                line.get(2).trim().replace(',', ';'), // no commas, it messes up the csv
                line.get(3).trim().toInt(),
                line.get(4).trim().replace(',', ';'), // choice_per_voting_computer
                )
            batches.add(line)
            count++
        }
    } catch (ex: Exception) {
        logger.error(ex) { "line = '$line' file = $filename" }
    }
    return batches
}
