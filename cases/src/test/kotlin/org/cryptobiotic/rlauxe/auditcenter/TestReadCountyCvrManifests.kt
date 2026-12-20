package org.cryptobiotic.rlauxe.auditcenter

import org.cryptobiotic.rlauxe.co.auditcenter.ManifestBatch
import org.cryptobiotic.rlauxe.co.election.*
import org.cryptobiotic.rlauxe.co.state.ClearBallotEntries
import org.cryptobiotic.rlauxe.co.state.ManifestEntries
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.sfn
import kotlin.io.path.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.test.Test
import kotlin.test.assertTrue

class TestReadCountyCvrManifests {
    val stateInput: ElectionInput = Co2026G()

    @Test
    fun read20206pCountyManifests() {
        val manifestDir = "${auditcenter}/2026/primary/files"
        val countySet = stateInput.counties().toSet()
        val manifests = readAuditcenterManifests(manifestDir, countySet)
        val stratas = stateInput.countyPopulation()

        println ("${sfn("CountyName", 20)}, sumCards, population, diff")
        var totalPopulation = 0
        var totalCards = 0
        var totalDiff = 0
        manifests.forEach { (countyName, batches) ->
            val sumCountyCards = batches.sumOf{ it.nballotCards }
            val population = stratas[countyName] ?: 0
            val diff = population - sumCountyCards
            println ("${sfn(countyName, 20)},  ${nfn(sumCountyCards, 6)},  ${nfn(population, 6)} ${nfn(diff, 6)}")
            totalCards += sumCountyCards
            totalPopulation += population
        }
        println ("${sfn("Total", 20)}, ${nfn(totalCards, 7)}, ${nfn(totalPopulation, 7)}, ${nfn(totalDiff, 5)} ")

        val notfound = countySet - manifests.keys
        if (notfound.isNotEmpty()) {
            println ("\ncounties not found = ${notfound} ")
        } else {
            println("\nfound all counties")
        }
    }

    @Test
    fun readOneCountyManifest() {
        val manifestFile = "${auditcenter}/2020/general/round_1/manifest-ElPaso.csv"
        val manifestBatches = ManifestBatch.readFromFile(manifestFile)
        val stratas = stateInput.countyPopulation()

        val sumCards = manifestBatches.sumOf{ it.nballotCards }

        println("$manifestFile: sumCards = $sumCards")
    }

    @Test
    fun checkGunnisonManifests() {
        val input = Co2020G()

        val countyInput = input.corlaCountyInput("Gunnison")!!
        val countyManifest = countyInput.readManifestEntries()
        println("Gunnison corlaCountyInput manifest totalCards = ${countyManifest.totalCards}")
        assertTrue ( countyManifest is ManifestEntries)

        val manifest = input.countyManifest("Gunnison")!!
        println("Gunnison countyManifest size = ${manifest.nballotCards}")
    }

    @Test
    fun checkGarfieldManifests() {
        val input = Co2020G()

        val countyInput = input.corlaCountyInput("Garfield")!!
        val countyManifest = countyInput.readManifestEntries()
        println("Gunnison countyInput.readManifestEntries() totalCards = ${countyManifest.totalCards}")
        assertTrue ( countyManifest is ClearBallotEntries)

        val manifest = input.countyManifest("Garfield")!!
        println("Gunnison input.countyManifest size = ${manifest.nballotCards}")
    }
}

fun readAuditcenterManifests(dir: String, counties: Set<String>): Map<String, List<ManifestBatch>> {
    val path = Path(dir) // or does votedatabase include

    val countyManifests = mutableListOf<Pair<String, List<ManifestBatch>>>()
    path.listDirectoryEntries().sorted().filter { it.fileName.toString().endsWith(".csv")}.forEach { subdir ->
        var countyFilename = subdir.fileName.toString().split(".")[0]
        if (counties.contains(mungeCountyName(countyFilename))) {
            countyManifests.add(Pair(mungeCountyName(countyFilename), ManifestBatch.readFromFile(subdir.toString())))
        } else {
            println("${subdir.fileName} not in county list")
        }
    }
    return countyManifests.toMap()
}

private fun mungeCountyName(countyFilename: String): String {
    if (countyFilename == "ClearCreek") return "Clear Creek"
    if (countyFilename == "ElPaso") return "El Paso"
    if (countyFilename == "KitCarson") return "Kit Carson"
    if (countyFilename == "LaPlata") return "La Plata"
    if (countyFilename == "LasAnimas") return "Las Animas"
    if (countyFilename == "RioBlanco") return "Rio Blanco"
    if (countyFilename == "RioGrande") return "Rio Grande"
    if (countyFilename == "SanMiguel") return "San Miguel"
    return countyFilename
}
