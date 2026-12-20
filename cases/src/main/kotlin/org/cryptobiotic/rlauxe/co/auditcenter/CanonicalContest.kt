package org.cryptobiotic.rlauxe.co.auditcenter

import io.github.oshai.kotlinlogging.KotlinLogging
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.election.defaultCharset
import org.cryptobiotic.rlauxe.co.election.yesnoCanon
import java.io.File

// compare to readGeneralCanonicalList

// one line for each contest and choice ~3K
// CountyName,ContestName,ContestChoices
// El Paso,City of Colorado Springs Ballot Question 300,"Yes/For,No/Against"

class CanonicalContest(
    val stateInput : ElectionInput,
    val contestName:String,
    choicesIn: List<String>
) {
    val counties =  mutableSetOf<String>()
    val choices = choicesIn.map { yesnoCanon(it) }.toSet()

    fun addCounty(county: String, choicesIn: List<String>) {
        val countyChoices = choicesIn.map { yesnoCanon(it) }.toSet()

        if (this.choices != countyChoices) {
            logger.info{"'$contestName' $county choices ($countyChoices) do not match other $counties: ${this.choices}"}
        }
        val added = counties.add(county)
        if (!added) {
            logger.info{"'$contestName' already has this county $county"}
        }
    }

    fun addCounties(counties: List<String>): CanonicalContest {
        this.counties.addAll(counties)
        return this
    }

    override fun toString(): String {
        val s1 = buildString{ choices.forEach { append("\"$it\",") } }
        val s2 = buildString{ counties.forEach { append("\"$it\",") } }
        return "CanonicalContest(this, \"$contestName\", listOf($s1)).addCounties(listOf($s2))"
    }

    companion object {
        private val logger = KotlinLogging.logger("CanonicalContest")
        private val headers = arrayOf("CountyName","ContestName","ContestChoices")

        fun readFromFile(filename: String, stateInput : ElectionInput): Map<String, CanonicalContest> {
            val file = File(filename)
            val format = CSVFormat.DEFAULT.builder()
                .setHeader(*headers)
                .setSkipHeaderRecord(true)
                .setIgnoreSurroundingSpaces(true) // Automatically trims leading and trailing spaces
                .get()

            val contests = mutableMapOf<String, CanonicalContest>()
            try {
                CSVParser.parse(file, defaultCharset, format).use { parser ->
                    for (record in parser) {
                        val countyName = record.get("CountyName")
                        if (countyName == "CountyName") continue // extra header

                        val contestName = record.get("ContestName")
                        val contestChoices=record.get("ContestChoices")
                        val choices = contestChoices.split(",").map { it.trim() }
                        val cc = contests.getOrPut(contestName) { CanonicalContest(stateInput, contestName, choices) }
                        cc.addCounty(countyName, choices)
                    }
                }
            } catch (e: Exception) {
                logger.error { "$filename error ${e.message}" }
                throw e
            }

            return contests.toSortedMap()
        }
    }

}