package org.cryptobiotic.rlauxe.co.verify

import org.cryptobiotic.rlauxe.co.election.*
import org.cryptobiotic.rlauxe.co.state.CorlaStateContestInfoBuilder
import kotlin.test.Test

// check name consistency in ElectionInput
class ShowElectionInput {
    val input: ElectionInput = Co2023()
    val canonical = input.canonicalContests()

    @Test
    fun showCanonicalContests() {
        println("---------- canonical contests")
        canonical.forEach { println( it.key )}
        println("there are ${canonical.size} auditcenter contests\n")

        println("---------- canonical contests in contestProgress file")
        var miss = 0
        val contestProgress = input.contestProgress()
        canonical.forEach {
            val round = contestProgress[it.key]
            if (round == null) {
                println("canon '${it.key}' missing in contestProgress file")
                miss++
            }
        }
        println(" missing $miss in contestProgress file\n" )

        println("---------- canonical contests in mergedContestInfo")
        var missInfo = 0
        val infoBuilder = CorlaStateContestInfoBuilder(input)
        canonical.forEach { (name, cc) ->
            if (infoBuilder.infosByName[name] == null) {
                println("canon '${name}' missing in infosByName (mergedContestInfo)")
                missInfo++
            }
        }
        println(" missing $missInfo in mergedContestInfo" )
    }

    @Test
    fun showCanonicalCounties() {
        val counties = input.counties()
        counties.forEach { println(it) }
        println("there are ${counties.size} auditcenter counties")
    }

    @Test
    fun showStrata() {
        val strata = input.countyStrataMap
        strata.values.forEach { println( "  $it" ) }
        println("there are ${strata.size} strata")
    }

    @Test
    fun showContestNc() {
        val contestNc = input.contestNc
        contestNc.forEach { println( it ) }
        println("there are ${contestNc.size} contestNc")
    }

    @Test
    fun showRoundContests() {
        println("there are ${input.contestProgress().size} roundContests")
        input.contestProgress().forEach { println( it )}
    }

    @Test
    fun showContestTabsAllCounties() {
        println("there are ${input.contestTabsAllCounties().size } contestTabsAllCounties")
        input.contestTabsAllCounties().values.forEach { println(" '${it.contestName}' == ${it.counties}")}
    }

    @Test
    fun showCountyTabsAllContests() {
        println("there are ${input.countyTabsAllContests().size} countyTabsAllContests")
        input.countyTabsAllContests().forEach { println( it )}
    }

    @Test
    fun showMvrs() {
        val ccr = input.cardComparison()
        println("there are ${ccr.countyMvrs.size} countyMvrs")
        println("there are ${ccr.mvrs.size} mvrs")
        println("there are ${ccr.stylesByCounty.size} stylesByCounty")
    }


    @Test
    fun showStrataPopulation() {
        println("\nthere are ${input.countyPopulation().size} strataPopulation")
        input.countyPopulation().forEach { println("  $it") }
    }

    @Test
    fun checkCanonicalNames() {
        CheckCanonicalNames(input)
    }

    @Test
    fun testAllNames() {
        electionInputs.forEach {
            println("==================================================")
            println(it.name())
            CheckCanonicalNames(it)
        }
    }

}