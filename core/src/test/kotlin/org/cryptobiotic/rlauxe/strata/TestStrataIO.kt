package org.cryptobiotic.rlauxe.strata

import org.cryptobiotic.rlauxe.persist.json.import
import org.cryptobiotic.rlauxe.persist.json.publishJson
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.util.Locations.testdataDir
import kotlin.io.path.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestStrataIO {

    val topdir = "$testdataDir/TestStrata"

    @Test
    fun testStrataIO() {
        val target = Stratum("Test1", 42, 1111,  0)
        val json = target.publishJson()
        val roundtrip = json.import()
        assertTrue(roundtrip.equals(target))
    }

    @Test
    fun testRoundtripIO() {
        val strata = List(1111) { Stratum("Test2", Random.nextInt(), Random.nextInt(), Random.nextInt()) }
        validateOutputDir(Path(topdir))
        writeStrataData(topdir, strata)
        val roundtrip = readStrataData(topdir)
        assertEquals(strata, roundtrip)
    }
}