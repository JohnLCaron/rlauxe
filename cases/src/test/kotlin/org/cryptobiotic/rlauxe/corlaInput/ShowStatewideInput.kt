package org.cryptobiotic.rlauxe.corlaInput

import org.cryptobiotic.rlauxe.co.input.Co2020G
import org.cryptobiotic.rlauxe.co.input.Co2024G
import org.cryptobiotic.rlauxe.co.input.makeCountyStrata
import org.cryptobiotic.rlauxe.corla.CorlaStateContestInfoBuilder
import kotlin.test.Test

// check name consistency in StatewideInput
class ShowStatewideInput {
    val input: StatewideInput = Co2020G()
    val canonical = input.canonicalContests()

    @Test
    fun showCanonicalContests() {
        println("---------- canonical contests")
        canonical.forEach { println( it.key )}
        println("there are ${canonical.size} auditcenter contests\n")

        println("---------- canonical contests in contestProgress file")
        var miss = 0
        val rounds = input.contestProgress()
        canonical.forEach {
            val round = rounds[it.key]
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
        CheckCanonicalNames(Co2024G())
    }

    @Test
    fun testAllNames() {
        statewideInputs.forEach {
            println("==================================================")
            println(it.name())
            CheckCanonicalNames(it)
        }
    }

}