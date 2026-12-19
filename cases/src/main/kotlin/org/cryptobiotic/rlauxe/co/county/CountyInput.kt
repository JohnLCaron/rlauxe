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
        return if (countyName == "Garfield" && (year.startsWith("2020"))) ClearBallotEntries(manifestSource)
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


fun readCorlaCvrs(year: String, countyName: String, cvrsSource: String): CorlaCountyCvrsIF {
    if (year == "2020") {
        if (countyName == "Larimer") return readCountyCvrs(cvrsSource, redaction = Redaction(RedactionStrategy(hasStyle = false)))
    }

    if (year.startsWith("2020")) {
        if (countyName == "Garfield") return ClearBallotCvrs(cvrsSource)
    }

    return when {
        (countyName == "Boulder") -> readCountyCvrs(cvrsSource, redaction = RedactionBoulder())
        else -> readCountyCvrs(cvrsSource)
    }
}
