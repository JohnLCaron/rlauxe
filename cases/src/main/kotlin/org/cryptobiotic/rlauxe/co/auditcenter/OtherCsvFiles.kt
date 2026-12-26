package org.cryptobiotic.rlauxe.co.auditcenter

import com.jsoizo.kotlincsv.csvReader
import com.jsoizo.kotlincsv.reader.readFromFile
import com.jsoizo.kotlincsv.reader.withHeader
import kotlin.text.toDouble

// TODO use apache commons

// 2026/primary/finalReports/CountyBallotManifestToCVRcomparison.csv
// county_name,scanner_id,batch_id,count_per_manifest,count_per_cvr_file,difference
data class ManifestCompare(
    val countyName: String,
    val scannerId: Int,
    val batchId: String,
    val countPerManifest: Int,
    val countPerCvrFile: Int,
    val difference: Int,
) {

    companion object {
        fun readFromFile(filename: String): List<ManifestCompare> {
            var result: List<ManifestCompare> = emptyList()
            val reader = csvReader()
            reader.readFromFile(filename) { rows ->
                result = rows.withHeader().map { row ->
                    ManifestCompare(
                        countyName = row["county_name"]!!,
                        scannerId = row["scanner_id"]!!.toInt(),
                        batchId = row["batch_id"]!!,
                        countPerManifest = row["count_per_manifest"]!!.toInt(),
                        countPerCvrFile = row["count_per_cvr_file"]!!.toInt(),
                        difference = row["difference"]!!.toInt(),
                    )
                }.toList()
            }
            return result
        }
    }
}

// name,filename,type,approx_count,size,status,timestamp,computed_hash,submitted_hash
// name,filename,type,approx_count,size,status,timestamp,computed_hash,submitted_hash
//Phillips,CVR_Export_20251113104134.csv,manifest,1344,122251,FAILED,2025-11-13 11:37:15.550688,E2A147F186657EF952C5A9198696505CABC7A1EAC75E7662C85863EFCE076CC2,E2A147F186657EF952C5A9198696505CABC7A1EAC75E7662C85863EFCE076CC2
//Arapahoe,Modified_CVR_Export_20251113144743.csv,manifest,174303,36186451,FAILED,2025-11-13 15:36:27.380832,4EAF3AC21EFD2D5695D91BDBAF9D99529CAF26D8B48620C0678471713D7ADC49,4EAF3AC21EFD2D5695D91BDBAF9D99529CAF26D8B48620C0678471713D7ADC49

data class UploadStatus(
    val name: String,
    val filename: String,
    val type:String,
    val approx_count: Int,
    val size:Int,
    val status:String,
    val timestamp: String,
    val computed_hash: String,
    val submitted_hash: String,
) {
    companion object {
        fun readFromFile(filename: String): List<UploadStatus> {
            var result: List<UploadStatus> = emptyList()
            val reader = csvReader()
            reader.readFromFile(filename) { rows ->
                result = rows.withHeader().map { row ->
                    UploadStatus(
                        name = row["name"]!!.trim(),
                        filename = row["filename"]!!.trim(),
                        type = row["type"]!!.trim(),
                        approx_count = row["approx_count"]!!.trim().toInt(),
                        size = row["size"]!!.trim().toInt(),
                        status = row["status"]!!.trim(),
                        timestamp = row["timestamp"]!!.trim(),
                        computed_hash = row["computed_hash"]!!.trim(),
                        submitted_hash = row["submitted_hash"]!!.trim(),
                    )
                }.toList()
            }
            return result
        }
    }
}

// 2026/primary/finalReports/ContestIDsByCounty.csv
// county_id,county_name,contest_name,contest_id
//1,Adams,United States Senator - DEM,509677
//1,Adams,Representative to the 120th United States Congress - District 4 - DEM,509679

// called from CO2026P
data class ContestIDsByCounty(
    val county_id: Int,
    val county_name: String,
    val contest_name:String,
    val contest_id: Int,
) {
    companion object {
        fun readFromFile(filename: String): List<ContestIDsByCounty> {
            var result: List<ContestIDsByCounty> = emptyList()
            val reader = csvReader()
            reader.readFromFile(filename) { rows ->
                result = rows.withHeader().map { row ->
                    ContestIDsByCounty(
                        county_id = row["county_id"]!!.trim().toInt(),
                        county_name = row["county_name"]!!.trim(),
                        contest_name = row["contest_name"]!!.trim(),
                        contest_id = row["contest_id"]!!.trim().toInt(),
                    )
                }.toList()
            }
            return result
        }
    }
}

// county_name,scanner_id,batch_id,count_per_manifest,count_per_cvr_file,difference
data class BatchCountComparison(
    val county_name: String,
    val scanner_id:Int,
    val batch_id: String,
    val count_per_manifest: Int,
    val count_per_cvr_file: Int,
    val difference: Int,
) {

    fun show() = buildString {
        append("$scanner_id-$batch_id-$count_per_manifest")
    }

    companion object {
        fun readFromFile(filename: String): List<BatchCountComparison> {
            var result: List<BatchCountComparison> = emptyList()
            val reader = csvReader()
            reader.readFromFile(filename) { rows ->
                result = rows.withHeader().map { row ->
                    BatchCountComparison(
                        county_name = row["county_name"]!!.trim(),
                        scanner_id = row["scanner_id"]!!.trim().toInt(),
                        batch_id = row["batch_id"]!!.trim(),
                        count_per_manifest = row["count_per_manifest"]!!.trim().toInt(),
                        count_per_cvr_file = row["count_per_cvr_file"]!!.trim().toInt(),
                        difference = row["difference"]!!.trim().toInt(),
                    )
                }.toList()
            }
            return result
        }
    }
}

// contest_id,contest,targeted,risk_limit,cards,margin_votes,diluted_margin,threshold,samples,risk_clean,mean_cards,sd_cards,mean_risk,sd_risk,p5_risk,p50_risk,p95_risk
// 590,Amendment 76 (CONSTITUTIONAL),yes,0.01,3276954,812987,0.247924,6.714e-05,220,7.274e-13,220.0,0.0,6.561e-12,5.147e-11,1e-12,1e-12,2e-12
data class ContestSamples(
    val contest_id: Int,
    val contest:String,
    val targeted: String,
    val risk_limit: Double?,
    val cards: Int,
    val margin_votes: Int,
    val diluted_margin: Double,
    val threshold: Double,
    val samples: Double,
    val risk_clean: Double,
    val mean_cards: Double,
    val sd_cards: Double,
    val mean_risk: Double,
    val sd_risk: Double,
    val p5_risk: Double,
    val p50_risk: Double,
    val p95_risk: Double,
) {

    companion object {
        fun readFromFile(filename: String): List<ContestSamples> {
            var result: List<ContestSamples> = emptyList()
            val reader = csvReader()
            reader.readFromFile(filename) { rows ->
                result = rows.withHeader().map { row ->
                    ContestSamples(
                        contest_id = row["contest_id"]!!.trim().toInt(),
                        contest = row["contest"]!!.trim(),
                        targeted = row["targeted"]!!.trim(),
                        risk_limit = doubleOrNull(row["risk_limit"]!!.trim()),
                        cards = row["cards"]!!.trim().toInt(),
                        margin_votes = row["margin_votes"]!!.trim().toInt(),
                        diluted_margin = row["diluted_margin"]!!.trim().toDouble(),
                        threshold = row["threshold"]!!.trim().toDouble(),
                        samples = row["samples"]!!.trim().toDouble(),
                        risk_clean = row["risk_clean"]!!.trim().toDouble(),
                        mean_cards = row["mean_cards"]!!.trim().toDouble(),
                        sd_cards = row["sd_cards"]!!.trim().toDouble(),
                        mean_risk = row["mean_risk"]!!.trim().toDouble(),
                        sd_risk = row["sd_risk"]!!.trim().toDouble(),
                        p5_risk = row["p5_risk"]!!.trim().toDouble(),
                        p50_risk = row["p50_risk"]!!.trim().toDouble(),
                        p95_risk = row["p95_risk"]!!.trim().toDouble(),
                    )
                }.toList()
            }
            return result
        }

        fun doubleOrNull(s: String): Double? {
            return if (s.isEmpty()) null else s.toDouble()
        }
    }
}


