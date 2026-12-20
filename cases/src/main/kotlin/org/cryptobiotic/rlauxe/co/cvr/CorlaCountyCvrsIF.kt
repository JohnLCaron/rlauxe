package org.cryptobiotic.rlauxe.co.cvr

import io.github.oshai.kotlinlogging.KotlinLogging
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.apache.commons.csv.CSVRecord
import org.cryptobiotic.rlauxe.co.election.defaultCharset
import org.cryptobiotic.rlauxe.util.ZipReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.util.zip.ZipInputStream

private val logger = KotlinLogging.logger("CorlaCvrs")

fun readCountyCvrs(source: String, redaction: Redaction = Redaction(), readRows: Boolean = true): CorlaCountyCvrsIF {
    return if (source.startsWith("/resources/"))
        readCountyCvrsFromResource(source, redaction = redaction, readRows=readRows)
    else readCountyCvrsFromFile(source, redaction = redaction, readRows=readRows)
}

fun readCountyCvrsFromFile(filename: String, redaction: Redaction = Redaction(), readRows: Boolean = true): CorlaCountyCvrsIF {
    val parser = if (filename.endsWith(".zip")) {
        val zipReader = ZipReader(filename)
        // by convention, the file inside is the filename with zip replaced by csv
        val lastPart = filename.substringAfterLast("/")
        val innerFilename = lastPart.replace(".zip", ".csv")
        val inputStream = zipReader.inputStream(innerFilename)
        val reader: Reader = InputStreamReader(inputStream, defaultCharset)
        CSVParser.parse(reader, CSVFormat.DEFAULT)

    } else {
        CSVParser.parse(File(filename), defaultCharset, CSVFormat.DEFAULT)
    }

    val corlaRawCvrs = DominionCvrs(filename, parser, redaction = redaction)
    if (readRows) corlaRawCvrs.readRows()
    return corlaRawCvrs
}

fun readCountyCvrsFromResource(resourcePath: String, redaction: Redaction = Redaction(), readRows: Boolean = true): CorlaCountyCvrsIF {
    val resourceStream = getCsvStreamFromResource(resourcePath)
    val reader: Reader = InputStreamReader(resourceStream, defaultCharset)
    val parser =  CSVParser.parse(reader, CSVFormat.DEFAULT)
    val corlaRawCvrs = DominionCvrs(resourcePath, parser, redaction = redaction)
    if (readRows) corlaRawCvrs.readRows()
    return corlaRawCvrs
}

private fun getCsvStreamFromResource(resourcePath: String): InputStream {
    var resourceStream =
        // DO NOT USE getClassLoader() !! (hoe many times do I have torepeat my mitales????)
        // object {}.javaClass.getClassLoader().getResourceAsStream(resourcePath) ?: throw IOException("$resourcePath does not exist")
        object {}.javaClass.getResourceAsStream(resourcePath) ?: throw IOException("$resourcePath does not exist")
    if (resourcePath.endsWith(".zip")) {
        val innerStream = getZippedCsvResourceStream(resourcePath, resourceStream)
        if (innerStream == null) throw IOException("zipped $resourcePath does not have the csv file inside")
        resourceStream = innerStream
    }
    return resourceStream
}

// TODO should InputStream implement Closeable?
private fun getZippedCsvResourceStream(resourcePath: String, resourceStream: InputStream): InputStream? {
    val lastPart = resourcePath.substringAfterLast("/")
    val innerFilename = lastPart.replace(".zip", ".csv")
    val zipStream = ZipInputStream(resourceStream)
    var zipEntry = zipStream.nextEntry
    while (zipEntry != null) {
        if (!zipEntry.isDirectory && zipEntry.name == innerFilename) {
            return zipStream
        }
        zipStream.closeEntry()
        zipEntry = zipStream.nextEntry
    }
    return null
}

// read through all the cvrs so that it can implement cardStyles, nrows,  redaction, ballotStyleUnique
interface CorlaCountyCvrsIF {
    val inputSource: String
    val electionName: String
    val formatVersion: String
    val redactionVersion: String
    val schema: CvrSchema
    fun cvrs(): Iterable<CvrRow>
    fun redaction(): RedactionIF
    fun cardStyleMap(): Map<CardStyleId, CvrCardStyle>
    fun cardStyles(): List<CvrCardStyle>
    fun ballotStyles(): BallotStyles
    fun nrows(): Int  // total row count
    fun unredactedCvrs(): Int
    fun redactedCvrs() = redaction().nredactedCvrs()

    fun headers(skipHeaders:List<CvrHeader>): List<String>
    fun hasBallotType(): Boolean
    fun countBlankPrecincts(): Int
    fun ballotStyleUnique(): Boolean
    fun rowHeaderCols(row: CvrRow, redact: List<CvrHeader>): String

    fun show() = "'$electionName' formatVersion='$formatVersion' redactionVersion='$redactionVersion' nrows=${nrows()} unredactedRows=${unredactedCvrs()} redactedRows=${redactedCvrs()}"
    fun getBallotType(line: CSVRecord): String
    fun parseHeader(line: CSVRecord, defCvrNumber: Int = -1): CvrRow
}