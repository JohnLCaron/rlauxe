package org.cryptobiotic.rlauxe.simulate

import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.auditcenter.CardComparisonResults
import org.cryptobiotic.rlauxe.auditcenter.MvrStyle
import org.cryptobiotic.rlauxe.co.auditcenter.TabulateCounty
import org.cryptobiotic.rlauxe.co.input.Co2024G
import org.cryptobiotic.rlauxe.co.simulate.EstCountyStyleNcards
import org.cryptobiotic.rlauxe.corla.CorlaStateContestInfoBuilder
import org.cryptobiotic.rlauxe.corlaCounty.CountyTabsConverter
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.trunc
import kotlin.collections.forEach
import kotlin.test.Test

class TestEstCountyStyleNcards {

    @Test
    fun testTrialCountyStyleNcards() {
        TrialCountyStyleNcards(Co2024G())
    }

    @Test
    fun testEstCountyStyleNcards() {
        val stateInput = Co2024G()
        val est = EstCountyStyleNcards(stateInput)

        val county = "Baca"
        val countyAcTabs = stateInput.countyTabsAllContests()[county]!!
        val contestInfoBuilder = CorlaStateContestInfoBuilder(stateInput)
        val converter = CountyTabsConverter(county, countyAcTabs, stateInput, contestInfoBuilder.infosByName)
        val countyInput = stateInput.corlaCountyInput(county)!!

        val styles = est.forCounty(county, converter, countyInput.countyPopulation(), show = true)
        styles.forEach { println(it) }
    }

    @Test
    fun testAllCountyStyleNcards() {
        val stateInput = Co2024G()
        val est = EstCountyStyleNcards(stateInput)

        stateInput.counties().forEach { county ->
            println("county $county")
            val countyAcTabs = stateInput.countyTabsAllContests()[county]!!
            val contestInfoBuilder = CorlaStateContestInfoBuilder(stateInput)
            val converter = CountyTabsConverter(county, countyAcTabs, stateInput, contestInfoBuilder.infosByName)
            val countyInput = stateInput.corlaCountyInput(county)!!

            est.forCounty(county, converter, countyInput.countyPopulation())
        }
    }
}

class TrialCountyStyleNcards(val input: StatewideInput) {

    init {
        val cc: CardComparisonResults = input.cardComparison()

        // MvrStyle(val id: Int, val contests: Set<String>) {
        //    var cardCount = 0
        val mvrStyleMap : Map<String, List<MvrStyle>> = cc.stylesByCounty.associate { it.countyName to it.styles.values.toList() }

        // are the contest names canonical ??
        val canonicalMap = input.canonicalContests()
        var allcanon = true
        var allmatch = true
        mvrStyleMap.map { (county, styleList) ->
            styleList.map { it.contests.toList() }.flatten().forEach { contestName ->
                if (canonicalMap[contestName] == null) {
                    println("No canonical contest named $contestName")
                    allcanon = false
                    if (input.matchCanonicalContest(county, contestName) == null) {
                        println("No canonical contest match $contestName")
                        allmatch = false
                    }
                }
            }
        }
        if (allcanon) println("contest names are canonical")
        if (allmatch) println("contest names match canonical")

        println()
        input.counties().forEach {
            val mvrStyle = mvrStyleMap[it]
            if (mvrStyle == null) println("No mvrStyle for county $it")
            else checkStrata(mvrStyle, input.countyStrataMap[it]!!, input.countyTabsAllContests()[it]!!)
        }

        val county = "Alamosa"
        println(showCounty(mvrStyleMap[county]!!, input.countyStrataMap[county]!!, input.countyTabsAllContests()[county]!!))
        println()

        estCounty(mvrStyleMap[county]!!, input.countyStrataMap[county]!!, input.countyTabsAllContests()[county]!!)
    }

    fun showCounty(mvrStyles: List<MvrStyle>, stratum: Stratum, countyTabs: Map<String, TabulateCounty>) = buildString {
        val contestWidth = 40
        val voteWidth = 5
        val contests = mvrStyles.map {  it.contests.toList() }.flatten().toSet().toList().sorted()
        append("${trunc("", contestWidth)} ")
        append("${trunc("votes", voteWidth)}, ")
        mvrStyles.forEach { style ->
            append("${nfn(style.cardCount(), 4)}, ")
        }
        appendLine()

        contests.forEach{ contest ->
            val votes = countyTabs[contest]?.sumVotes() ?: 0
            append("${trunc(contest, contestWidth)} ")
            append("${nfn(votes, voteWidth)}, ")
            mvrStyles.forEach { style ->
                if (style.contests.contains(contest))
                    append("${nfn(1, 4)}, ") else append("${nfn(0, 4)}, ")
            }
            appendLine()
        }
    }

    // (cv1, cv2, cv3, cv4, ...) = (s1, s2, s3, ...) x (sn1, sn2, sn3, ...)T
    // s1 = (c1, c2, c3, c4, ...)T   = 1 if style_i has contest_j else 0
    //
    // subject to Sigma(sn_i) = county total cards
    // cv_j = contest cards in contest_j

    // contest cards = contest votes + contest undervotes, both >= 0. we know contest votes, but not undervotes.
    // so you could just say that cv_j <= contest cards

    // 1. ignore contests not in mvrs
    // 2. chose sn_i such that undervotes is bounded

    fun checkStrata(mvrStyles: List<MvrStyle>, stratum: Stratum, countyTabs: Map<String, TabulateCounty>) {
        val county = stratum.strataName
        val nmvrs = stratum.nmvrs
        val pop = stratum.population

        if (stratum.nmvrs != mvrStyles.sumOf { it.cardCount() }) println("${stratum.strataName} doesnt agree")

        // we need the county tabs
        //val agree = if (stratum.nmvrs == mvrStyles.sumOf { it.cardCount() }) "" else "** ${stratum.nmvrs}"
        //println("${stratum.strataName} ncards=${stratum.population} nstyles=${mvrStyles.size} nmvrs=$nmvrs $agree")
    }
}

fun estCounty(styles: List<MvrStyle>, stratum: Stratum, tabs: Map<String, TabulateCounty>) = buildString {
    println(stratum)
    // data class Rake(val contests: List<String>, val tabs: Map<String, Int>, val styles: List<MvrStyle>) {
    val contests = styles.map {  it.contests.toList() }.flatten().toSet().toList().sorted()
    val rake = Rake(contests, tabs.mapValues { it.value.sumVotes() }, styles)
    var fac = 1
    var accum = 1

    var ncards = rake.ncards(fac)
    val need = stratum.population / ncards
    println("need = $need to get ${rake.ncards(need)}")
    val diffs = rake.compute(need)
    println("undervotes")
    diffs.forEachIndexed { idx, it ->
        val name = contests.get(idx)
        val votes = tabs[name]?.sumVotes() ?: 1
        val pct = 100.0 * it / votes.toDouble()
        println("$it out of ${votes} pct = $pct")
    }

    while (ncards < stratum.population) {
        val diffs = rake.compute(fac)
        accum = diffs.sum()
        ncards = rake.ncards(fac)
        println("$fac == $ncards == $accum")
        fac += 10
    }
}

data class Rake(val contests: List<String>, val tabs: Map<String, Int>, val styles: List<MvrStyle>) {

    fun ncards(fac: Int): Int {
        var accum = 0
        styles.forEach { style ->
            accum += fac * style.cardCount()
        }
        return accum
    }

    fun compute(fac: Int): List<Int> {
        return contests.map { contest ->
            var accum = 0
            styles.forEach { style ->
                if (style.contests.contains(contest)) {
                    accum += fac * style.cardCount()
                }
            }
            val t1 = tabs[contest]!!
            tabs[contest]!! - accum
        }
    }
}
