package org.cryptobiotic.rlauxe.persist

import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.roundToClosest
import org.cryptobiotic.rlauxe.workflow.AuditManager
import org.cryptobiotic.rlauxe.workflow.PersistedWorkflow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestCountyAuditRecord {
    val corlaData = "$cases/corla/2020"

    @Test
    fun testReadFrom() {
        val countyAuditRecord = CountyAuditRecord.readFrom(corlaData)!!

        val workflow = PersistedWorkflow(countyAuditRecord, mvrWrite = false)
        val manager = workflow.auditManager()
        val manifest = manager.sortedManifest()

        assertEquals(19, manager.pools()?.size ?: 0)
        assertEquals(971, manager.styles()?.size ?: 0)
        println("manifest.ncards = ${manifest.ncards}")
        assertEquals(4125914, manifest.ncards)

        val countyPools = manager.countyTabulations()
        println("countyPools size = ${ countyPools?.size ?: 0 }")
        assertEquals(63, countyPools?.size ?: 0)

        val countyCvrPools = manager.countyCvrTabulations()
        println("countyCvrPools size = ${ countyCvrPools?.size ?: 0 }")
        assertEquals(0, countyCvrPools?.size ?: 0)
    }

    @Test
    fun testReadCountyPools() {
        val countyAuditRecord = AuditRecord.read(corlaData)!! as CountyAuditRecord
        val manager: AuditManager = PersistedWorkflow(countyAuditRecord).auditManager()
        val countyPools = manager.countyTabulations()!!
        println("countyPools= ${countyPools.size}")
        assertEquals(63, countyPools.size)
    }

    @Test
    fun readCountyFiles() {
        val countyAuditRecord = AuditRecord.read(corlaData)!!
        assertTrue(countyAuditRecord is CountyAuditRecord)

        // when you call this, you have to read through the mvrs !
        val countyContestData = countyAuditRecord.countyContestData
        val contestCounties =  mutableMapOf<Int, MutableList<CountyContestData>>()
        for (countyContest in countyContestData) {
            val counties = contestCounties.getOrPut(countyContest.id) { mutableListOf() }
            counties.add(countyContest)
        }
        val counties = contestCounties[382]!!
        val myCounty = counties.find{ it.countyName == "Chaffee"}!!
        val sumAll = counties.sumOf { it.nPop }
        val pct = myCounty.nPop/sumAll.toDouble()
        val pctn = roundToClosest( pct)
        println("pct = $pct == $pctn")
    }
}