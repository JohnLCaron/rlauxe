@file:OptIn(ExperimentalSerializationApi::class)
package org.cryptobiotic.rlauxe.persist.json

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.util.ErrorMessages

import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/*
data class AuditCreationConfig(
    val auditType: AuditType, // must agree with ElectionInfo
    val riskLimit: Double = 0.05,
    val seed: Long = secureRandom.nextLong(),
    val riskMeasuringSampleLimit: Int? = null, // the number of samples we are willing to audit; this turns the audit into a "risk measuring" audit

    val persistedWorkflowMode: PersistedWorkflowMode =
        if (auditType.isClca()) PersistedWorkflowMode.testClcaSimulated else PersistedWorkflowMode.testPrivateMvrs,

    val other: Map<String, String> = emptyMap(),    // soft parameters
)
*/

@Serializable
data class AuditCreationConfigJson(
    val auditType: AuditType,
    val riskLimit: Double,
    val seed: String,  // dont trust JSON long parsing, see Issue#253
    val prng: String = "OurPrng",
    val maximum: Int? = null,
    val riskMeasuringSampleLimit: Int?,
    val other: Map<String, String>?,
)

fun AuditCreationConfig.publishJson() = AuditCreationConfigJson(
    this.auditType,
    this.riskLimit,
    seed = this.seed,
    this.prng,
    this.maximum,
    this.riskMeasuringSampleLimit,
    other = if (this.other.isEmpty()) null else this.other,
)

fun AuditCreationConfigJson.import() = AuditCreationConfig(
    this.auditType,
    this.riskLimit,
    seed = this.seed,
    this.prng,
    this.maximum,
    this.riskMeasuringSampleLimit,
    this.other ?: emptyMap(),
)

/////////////////////////////////////////////////////////////////////////////////

fun writeAuditCreationConfigJsonFile(creation: AuditCreationConfig, filename: String) {
    val json = creation.publishJson()
    val jsonReader = Json { explicitNulls = false; ignoreUnknownKeys = true; prettyPrint = true }
    FileOutputStream(filename).use { out ->
        jsonReader.encodeToStream(json, out)
        out.close()
    }
}

fun readAuditCreationConfigJsonFile(filename: String): Result<AuditCreationConfig, ErrorMessages> {
    val errs = ErrorMessages("readAuditCreationConfigJsonFile '${filename}'")
    val filepath = Path.of(filename)
    if (!Files.exists(filepath)) {
        return errs.add("file does not exist")
    }
    val jsonReader = Json { explicitNulls = false; ignoreUnknownKeys = true }

    return try {
        Files.newInputStream(filepath, StandardOpenOption.READ).use { inp ->
            val json = jsonReader.decodeFromStream<AuditCreationConfigJson>(inp)
            val auditConfig = json.import()
            if (errs.hasErrors()) Err(errs) else Ok(auditConfig)
        }
    } catch (t: Throwable) {
        errs.add("Exception= ${t.message} ${t.stackTraceToString()}")
    }
}

fun readAuditCreationConfigUnwrapped(filename: String): AuditCreationConfig? {
    val result = readAuditCreationConfigJsonFile(filename)
    return if (result.isOk) result.unwrap() else null
}