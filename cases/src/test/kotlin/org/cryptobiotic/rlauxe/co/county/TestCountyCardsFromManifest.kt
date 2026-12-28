package org.cryptobiotic.rlauxe.co.county

import org.cryptobiotic.rlauxe.co.election.Co2020G
import kotlin.test.Test

class TestCountyCardsFromManifest {

    @Test
    fun testCountyCardsFromManifest() {
        val input = Co2020G()
        val countyInput = input.countyInput("Baca")!!
        val ccm = CountyCardsFromManifest(countyInput) // cant call this on Baca
    }
}