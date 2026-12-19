package org.cryptobiotic.rlauxe.corlaInput

import org.cryptobiotic.rlauxe.co.election.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class TestReadManifests {

    @Test
    fun testReadOneManifest() {
        testReadManifests(Co2023())
    }

    @Test
    fun testReadAllManifests() {
        testReadManifests(Co2020G(), 62, 4114582) // Gunnison is not in the stateManifest
        testReadManifests(Co2022P())
        testReadManifests(Co2023())
        testReadManifests(Co2024G())
        testReadManifests(Co2025())
        testReadManifests(Co2026P())
        testReadManifests(Co2026PMerged())
        testReadManifests(Co2026PwithCvrs(), 4, 191429)
        testReadManifests(Co2026G())
    }

    fun testReadManifests(input: ElectionInput, expectCounties: Int? = null, expectCards: Int? = null) {
        println("----------------------------------------")
        println(input.name())
        val sm = input.statewideManifest()
        assertNotNull(sm)
        println("  totalCards in statewideManifest = ${sm.totalCards} ncounties = ${sm.manifests.size}")
        var count = 0
        input.counties().forEach {
            val cm = input.countyManifest(it)
            if (cm != null) {
                println("   $it: ncards = ${cm.nballotCards}")
                count += cm.nballotCards
            } else {
                println("*** cant find county manifest $it")
                input.countyManifest(it)
            }
        }
        println("ncounties = ${input.counties().size}")
        assertEquals(expectCounties?: input.counties().size, sm.manifests.size)
        assertEquals(expectCards ?: count, sm.totalCards)
    }

    @Test
    fun testCountyInput() {
        val input = Co2020G()
        input.counties().forEach { county ->
            getCountyInput(input, county)
        }
    }

    @Test
    fun testRedactionOneCounty() {
        val input = Co2020G()
        val countyInput = input.corlaCountyInput("Jefferson")!!
        val corlaCvrs = countyInput.readCorlaCvrs()
        println(corlaCvrs.nrows())
        println(corlaCvrs.redaction())
        println(corlaCvrs.redaction().nredactedCvrs())
        println(corlaCvrs.redactedCvrs())
    }

    fun getCountyInput(input: ElectionInput, county: String) {
        println(county)
        val countyInput = input.corlaCountyInput(county)
        if (countyInput != null) {
            println(countyInput.manifestSource)
            println(countyInput.readManifestEntries().totalCards)
        }

        val countyTabs = input.countyTabsAllContests()
        println(countyTabs[county])
        println()
    }

}