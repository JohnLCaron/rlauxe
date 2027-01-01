package org.cryptobiotic.rlauxe.corla

import io.github.oshai.kotlinlogging.KotlinLogging
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.cryptobiotic.rlauxe.co.election.defaultCharset
import java.io.File
import kotlin.text.toDouble
import kotlin.text.toInt

private val logger = KotlinLogging.logger("ReadCsvFiles")

// NOT USED
// "parameters, N, margin, status, nrounds, samplesUsed, notUsed, nmvrs, failPct, usedStddev, mvrMargin, errors, distribution\n")
data class CoSimResult(
    val error: Double,
    val trial: Int,
    val rmsRisk: Double,
    val nmvrsByRound: List<Int>,
) {

    val nmvrs = nmvrsByRound.sum()

    companion object {
        fun readFromFile(filename: String): List<CoSimResult> {
            val results = mutableListOf<CoSimResult>()

            val file = File(filename)
            val format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreSurroundingSpaces(true) // Automatically trims leading and trailing spaces
                .get()

            CSVParser.parse(file, defaultCharset, format).use { parser ->
                for (record in parser) {
                    val error = record.get("errors").toDouble()
                    val trial = record.get("trial").toInt()
                    val rmsRisk = record.get("rmsRisk").toDouble()

                    val nmvrsByRound = mutableListOf<Int>()
                    var idx = 3
                    while (idx < record.size()) {
                        nmvrsByRound.add(record.get(idx).toInt())
                        idx++
                    }
                    val result = CoSimResult(error, trial, rmsRisk, nmvrsByRound)
                    // println(result)
                    results.add(result)
                }
            }
            return results
        }
    }
}

data class CoSimRiskResult(
    val error: Double,
    val trial: Int,
    val rmsRisk: Double,
    val riskByContest: List<Double>,
) {

    companion object {
        fun readFromFile(filename: String): List<CoSimRiskResult> {
            val results = mutableListOf<CoSimRiskResult>()

            val file = File(filename)
            val format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreSurroundingSpaces(true) // Automatically trims leading and trailing spaces
                .get()

            var first = true
            CSVParser.parse(file, defaultCharset, format).use { parser ->
                for (record in parser) {
                    if (first) {
                        val ids = mutableListOf<Int>()
                        var idx = 3
                        while (idx < record.size()) {
                            ids.add(record.get(idx).toInt())
                            idx++
                        }
                        println("ncontests = ${ids.size}")
                        first = false
                    } else {
                        val error = record.get("error").toDouble()
                        val trial = record.get("trial").toInt()
                        val rmsRisk = record.get("rmsRisk").toDouble()

                        val riskByContest = mutableListOf<Double>()
                        var idx = 3
                        while (idx < record.size()) {
                            riskByContest.add(record.get(idx).toDouble())
                            idx++
                        }
                        val result = CoSimRiskResult(error, trial, rmsRisk, riskByContest)
                        // println(result)
                        results.add(result)
                    }
                }
            }
            return results
        }
    }
}