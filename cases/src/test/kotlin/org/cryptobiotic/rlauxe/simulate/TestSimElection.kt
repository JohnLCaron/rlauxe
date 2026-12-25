package org.cryptobiotic.rlauxe.simulate

import org.cryptobiotic.rlauxe.co.simulate.SimElection
import org.cryptobiotic.rlauxe.util.Locations.cases
import kotlin.test.Test


class TestSimElection {

    @Test
    fun testSimElection() {
        val sim = SimElection("$cases/corla/2020")
        sim.simulate()
    }
}