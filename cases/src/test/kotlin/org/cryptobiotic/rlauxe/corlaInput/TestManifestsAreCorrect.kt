package org.cryptobiotic.rlauxe.corlaInput

import org.cryptobiotic.rlauxe.co.input.Co2020G
import org.junit.jupiter.api.Assertions.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

// if the manisests are wrong, they wont agree wioth the MvrComparisions
class TestManifestsAreCorrect {

    @Test
    fun testOneManifest() {
        // CorlaPrngState manifest.totalCards=4114582
        // sum(strata) including [Gunnison, San Juan] = 4126485
        // county='=Total', population=4126394 from
        // 4126485-4126394 = 91
        testCorrectManifests(Statewide2023Coordinated())

        // testCorrectManifests(Statewide2022Primary())
    }

    @Test
    fun testAllManifests() {
        testCorrectManifests(Co2020G(), 4114582, 7270, 299, listOf("Gunnison", "San Juan"))
        testCorrectManifests(Statewide2022Primary())
        testCorrectManifests(Statewide2023Coordinated())
        testCorrectManifests(Statewide2024General())
        testCorrectManifests(Statewide2025Coordinated())
        testCorrectManifests(Statewide2026Primary())
        testCorrectManifests(Statewide2026PMerged())
        testCorrectManifests(Statewide2026PwithCvrs())
        testCorrectManifests(Statewide2026General())
    }

    fun testCorrectManifests(input: StatewideInput, expectPop: Int = 0, expectCounty: Int = 0, expectState: Int = 0, skip: List<String> = emptyList()) {
        println("----------------------------------------")
        println(input.name())
        var pop = 0
        var skipped = 0
        var countyMvrs = 0
        var stateMvrs = 0
        input.countyStrataMap.forEach { (county, strata) ->
            println(strata)
            countyMvrs += strata.countyMvrs
            stateMvrs += strata.stateMvrs

            if (skip.contains(county)) {
                skipped += strata.population
            } else {
                pop += strata.population
            }

            if (county == "Teller") {
                val countyInput = input.corlaCountyInput(county)!!
                println("  state population = ${input.countyPopulation()["Teller"]}")
                println("  countyInput population = ${countyInput.countyPopulation()}")
            }

            // if (!zeroCounties.contains(county)) assertTrue(strata.nmvrs > 0, county)
        }
        println()
        println(" total countyMvrs = ${countyMvrs}; stateMvrs = ${stateMvrs}, sum(strata) = ${pop}; ")
        println("expect countyMvrs = ${expectCounty}; stateMvrs = ${expectState}, expectPop = ${expectPop}; ")
        println("statewide manifest totalCards =  = ${input.statewideManifest().totalCards} sum(strata) minus ($skip) = $pop")
        println("sum(strata) including $skip = ${pop+skipped}")
        // println("statewide manifest counties = ${input.statewideManifest().manifests.size}; strata=${input.countyStrataMap.size}")
        //assertEquals(expectCards ?: count, sm.totalCards)

        if (expectCounty != 0) assertEquals(expectCounty, countyMvrs)
        if (expectState != 0) assertEquals(expectState, stateMvrs)

        assertEquals(input.statewideManifest().totalCards, pop)
        if (expectPop != 0) assertEquals(expectPop, input.statewideManifest().totalCards)
    }

}