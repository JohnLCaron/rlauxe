package org.cryptobiotic.rlauxe.corlaInput

import org.cryptobiotic.rlauxe.co.input.Co2020G
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class TestReadManifests {

    @Test
    fun testReadOneManifest() {
        testReadManifests(Statewide2026General())
    }

    @Test
    fun testReadAllManifests() {
        testReadManifests(Co2020G())
        testReadManifests(Statewide2022Primary())
        testReadManifests(Statewide2023Coordinated())
        testReadManifests(Statewide2024General())
        testReadManifests(Statewide2025Coordinated())
        testReadManifests(Statewide2026Primary())
        testReadManifests(Statewide2026PMerged())
        testReadManifests(Statewide2026PwithCvrs(), 4, 191429)
        testReadManifests(Statewide2026General())
    }

    fun testReadManifests(input: StatewideInput, expectCounties: Int? = null, expectCards: Int? = null) {
        println("----------------------------------------")
        println(input.name())
        val sm = input.statewideManifest()
        val smmap = sm.manifests.associateBy{ it.county }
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
        assertEquals(input.counties().size, expectCounties ?: sm.manifests.size)
        assertEquals(count, expectCards ?: sm.totalCards)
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

    fun getCountyInput(input: StatewideInput, county: String) {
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