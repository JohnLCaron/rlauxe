package org.cryptobiotic.rlauxe.co.auditcenter

import io.github.oshai.kotlinlogging.KotlinLogging
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.cryptobiotic.rlauxe.co.election.defaultCharset
import java.io.File
import java.nio.file.Files
import kotlin.io.path.Path

// County,Tabulator ID,Batch #,# of Ballots Cards,Location
//  Morgan,102,1,50,Box 1
//  Morgan,102,2,50,Box 1

data class ManifestBatch(
    val countyName: String,
    val tabulatorNum: Int,
    val batchId: String,
    val nballotCards: Int,
    val location: String,
)  {
    fun show() = buildString {
        append("$tabulatorNum-$batchId-$nballotCards")
    }

    companion object {
        private val logger = KotlinLogging.logger("ManifestBatch")
        private val headers = arrayOf("County", "Tabulator", "ID", "Batch", "# of Ballot Cards", "Location")

        fun readFromFile(filename: String): List<ManifestBatch> {
            if (!Files.exists(Path(filename))) {
                logger.error { "$filename does not exist" }
                return emptyList()
            }

            val results = mutableListOf<ManifestBatch>()

            try {
                val file = File(filename)
                val format = CSVFormat.DEFAULT.builder()
                    .setHeader(*headers)
                    .setSkipHeaderRecord(true)
                    .setIgnoreSurroundingSpaces(true) // Automatically trims leading and trailing spaces
                    .get()

                CSVParser.parse(file, defaultCharset, format).use { parser ->
                    for (record in parser) {
                        val contest = ManifestBatch(
                            countyName = record.get(0),
                            tabulatorNum = record.get(1).toInt(),
                            batchId = record.get(2).replace(',', ';'), // no commas, it messes up the csv,
                            nballotCards = record.get(3).toInt(),
                            location = record.get(4).replace(',', ';'), // no commas, it messes up the csv,
                        )
                        results.add(contest)
                    }
                }
            } catch (e: Exception) {
                logger.error { "$filename error ${e.message}" }
                throw e
            }
            return results
        }
    }
}