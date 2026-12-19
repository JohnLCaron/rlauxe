package org.cryptobiotic.rlauxe.corlaInput

import org.cryptobiotic.rlauxe.co.election.Co2026P
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class TestElectionInputs {

    @Test
    fun read2026p() {
        val target = Co2026P()
        assertEquals(63, target.counties().size)
        assertEquals("Broomfield", target.counties().last())
    }
}