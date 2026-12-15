@file:OptIn(ExperimentalSerializationApi::class)
package org.cryptobiotic.rlauxe.persist.json

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.cryptobiotic.rlauxe.persist.validateOutputDirOfFile
import org.cryptobiotic.rlauxe.util.ErrorMessages

import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.text.toLong

private val logger = KotlinLogging.logger("SamplePrnsJson")

@Serializable
data class SamplePrnsJson(
    val samplePrns: List<String>, // dont trust JSON long parsing, see Issue#253
)

fun List<Long>.publishJson() = SamplePrnsJson(
    this.map { it.toString(radix=16) },
)

fun SamplePrnsJson.import(): List<Long> {
    return this.samplePrns.map{ it.toLong(radix=16) }
}

fun writeSamplePrnsJsonFile(samplePrns: List<Long>, filename: String): ErrorMessages {
    val errs = validateOutputDirOfFile(filename)
    if (errs.hasErrors()) return errs

    val samplesj = samplePrns.publishJson()
    val jsonReader = Json { explicitNulls = false; ignoreUnknownKeys = true; prettyPrint = true }
    FileOutputStream(filename).use { out ->
        jsonReader.encodeToStream(samplesj, out)
        out.close()
    }
    return errs
}

fun readSamplePrnsJsonFile(filename: String): Result<List<Long>, ErrorMessages> {
    val errs = ErrorMessages("readSamplePrnsJsonFile '${filename}'")
    val filepath = Path.of(filename)
    if (!Files.exists(filepath)) {
        return errs.add("file does not exist")
    }
    val jsonReader = Json { explicitNulls = false; ignoreUnknownKeys = true }

    return try {
        Files.newInputStream(filepath, StandardOpenOption.READ).use { inp ->
            val cvrs = jsonReader.decodeFromStream<SamplePrnsJson>(inp)
            if (errs.hasErrors()) Err(errs) else Ok(cvrs.import())
        }
    } catch (t: Throwable) {
        errs.add("Exception= ${t.message} ${t.stackTraceToString()}")
    }
}

fun readSamplePrns(filename: String): List<Long> {
    val resultSamples = readSamplePrnsJsonFile(filename)
    if (resultSamples.isErr) logger.error{"$resultSamples"}
    require(resultSamples.isOk)
    return resultSamples.unwrap() // these are the samples we are going to audit.
}