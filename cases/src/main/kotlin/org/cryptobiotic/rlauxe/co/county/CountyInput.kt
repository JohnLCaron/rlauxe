package org.cryptobiotic.rlauxe.co.county

import org.cryptobiotic.rlauxe.auditcenter.ManifestBatch
import org.cryptobiotic.rlauxe.auditcenter.readCountyManifestCsv
import org.cryptobiotic.rlauxe.co.cvr.CorlaCountyCvrsIF
import org.cryptobiotic.rlauxe.co.cvr.ClearBallotCvrs
import org.cryptobiotic.rlauxe.co.cvr.Redaction
import org.cryptobiotic.rlauxe.co.cvr.RedactionBoulder
import org.cryptobiotic.rlauxe.co.cvr.RedactionStrategy
import org.cryptobiotic.rlauxe.co.cvr.readCountyCvrs
import org.cryptobiotic.rlauxe.co.state.ClearBallotEntries
import org.cryptobiotic.rlauxe.co.state.CountyManifest
import org.cryptobiotic.rlauxe.co.state.CountyManifestIF
import org.cryptobiotic.rlauxe.co.state.ManifestEntries

// could call it CountyCvrInput and CountyNoCvrInput
interface CountyInput {
    val electionName: String
    val countyName: String
    val manifestSource: String
    val cvrsSource: String
    val year: String

    fun readCorlaCvrs(): CorlaCountyCvrsIF {
        return readCorlaCvrs(year, countyName, cvrsSource)
    }

    fun readManifestEntries(): ManifestEntries {
        // Clear Ballot format
        return if (isClearBallot(year = year, countyName = countyName)) ClearBallotEntries(manifestSource)
               else ManifestEntries(manifestSource)
    }

    fun countyPopulation(): Int
    fun contestNameCleanup(name: String) = name
    fun candidateNameCleanup(name: String) = name
    fun hasCvrs() = true

    fun name() = electionName
    fun ncontests() = -1  // unknown at the moment
    fun nuncontested() = -1 // unknown at the moment
}

class CountyInputNoCvrs(
    override val countyName: String,
    override val manifestSource: String,
    override val year: String,
): CountyInput {
    override fun hasCvrs() = false

    override val electionName = "${countyName}$year"
    override val cvrsSource = "NONE"
    val countyManifest: CountyManifest

    init {
        val mainfestList = readCountyManifestCsv(manifestSource)
        countyManifest = CountyManifest(countyName, mainfestList)
    }

    override fun countyPopulation() = countyPopulation
    private val countyPopulation by lazy {
        readManifestEntries().totalCards
    }
}

class CountyInputNoCvrsAmended(
    override val countyName: String,
    override val manifestSource: String,
    override val year: String,
    val addendum: List<ManifestBatch>
): CountyInput {
    override fun hasCvrs() = false

    override val electionName = "${countyName}$year"
    override val cvrsSource = "NONE"

    override fun countyPopulation() = countyPopulation
    private val countyPopulation by lazy {
        readManifestEntries().totalCards
    }

    override fun readManifestEntries(): ManifestEntries {
        val org = ManifestEntries(manifestSource)
        return ManifestEntries(org.manifestBatches + addendum)
    }
}

class CountyInputNoManifest(
    override val countyName: String,
    override val year: String,
    val population: Int,
): CountyInput {
    override fun hasCvrs() = false

    override val electionName = "${countyName}$year"
    override val cvrsSource = "NONE"

    override val manifestSource = "FakeCountyManifestFor$countyName"
    val countyManifest: CountyManifestIF

    init {
        countyManifest = FakeCountyManifest(countyName, population)
    }

    override fun readManifestEntries() = ManifestEntries(countyManifest.batches)
    override fun countyPopulation() = population
}


fun readCorlaCvrs(year: String, countyName: String, cvrsSource: String): CorlaCountyCvrsIF {
    if (year == "2020") {
        if (countyName == "Larimer") return readCountyCvrs(cvrsSource, redaction = Redaction(RedactionStrategy(hasStyle = false)))
    }

    if (isClearBallot(year = year, countyName = countyName)) return ClearBallotCvrs(cvrsSource)

    return when {
        (countyName == "Boulder") -> readCountyCvrs(cvrsSource, redaction = RedactionBoulder())
        else -> readCountyCvrs(cvrsSource)
    }
}

class FakeCountyManifest(override val county: String, val population: Int): CountyManifestIF {
    override val batches = mutableListOf<ManifestBatch>()
    override val nballotCards = population

    init {
        val nbatches = population / 100
        repeat(nbatches) {
            // data class ManifestBatch(
            //    val countyName: String,
            //    val tabulatorNum: Int,
            //    val batchId: String,
            //    val nballotCards: Int,
            //    val location: String,
            batches.add(ManifestBatch(county, 42, "batch${it+1}", 100, "location${it+1}"))
        }
        val leftover = population - 100 * nbatches
        if (leftover > 0) {
            batches.add(ManifestBatch(county, 43, "batch${nbatches+1}", leftover, "location${nbatches+1}"))
        }
    }

    override fun idFromIndex(index: Int, manifestStartIdx: Int): String {
        val nbatches = batches.size
        var batchIdx = index / 100
        if (batchIdx >= nbatches) {
            throw RuntimeException("county $county index=$index out of bounds")
        }
        val batch = batches[batchIdx]
        val indexInBatch = if (batchIdx == 0) index else index - batchBound(batchIdx-1)

        return "$county: ${batch.tabulatorNum}-${batch.batchId}-${indexInBatch}"
    }

    fun batchBound(idx: Int) = (idx+1) * 100
}

fun isClearBallot(year: String, countyName: String): Boolean {
    if (year.startsWith("2020") && countyName == "Garfield") return true
    if (year.startsWith("2023") && countyName == "Lincoln") return true
    return false
}

