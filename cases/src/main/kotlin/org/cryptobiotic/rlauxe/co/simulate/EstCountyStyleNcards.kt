package org.cryptobiotic.rlauxe.co.simulate

import org.cryptobiotic.rlauxe.audit.StyleIF
import org.cryptobiotic.rlauxe.auditcenter.CardComparisonResults
import org.cryptobiotic.rlauxe.auditcenter.MvrStyle
import org.cryptobiotic.rlauxe.co.auditcenter.TabulateCounty
import org.cryptobiotic.rlauxe.corlaCounty.CountyTabsConverter
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.strata.Stratum
import java.util.BitSet
import kotlin.collections.forEach

// and then the miracle happens ...
// suppose we have county -> style -> ncards
// then we can simulate cvrs using Vunder

// do it for all counties in case we decide to balance multi county contests.
// first pass they are independent

class EstCountyStyleNcards(val input: StatewideInput) {
    val mvrStyleMap: Map<String, List<MvrStyle>>  // countyName -> styles
    // val countyContestMap: Map<String, Map<String, Int>>  // countyName -> contestName -> canonical Id

    init {
        val cc: CardComparisonResults = input.cardComparison()
        mvrStyleMap = cc.stylesByCounty.associate { it.countyName to it.styles.values.toList() }

        /* countyContestMap = mvrStyleMap.map { (countyName, styles) ->
            val contestNames: List<String> = styles.map { it.contests.toList() }.flatten().toSet().toList()
            val contestIds: List<Pair<String, Int>> = contestNames.map { Pair(it, converter.convertNameToCanonicalId(it)) }
            Pair(countyName, contestIds.toMap())
        }.toMap() */
    }

    fun forCounty(countyName: String, converter: CountyTabsConverter, countyCardCount: Int, show: Boolean = false): List<EstMvrStyle> {
        val countyMvrStyles = mvrStyleMap[countyName]
        if (countyMvrStyles == null) return emptyList()

        val contestNames: Set<String> = countyMvrStyles.map { it.contests }.flatten().toSet()
        val contestIds: Map<String, Int> = contestNames.map { Pair(it, converter.convertNameToCanonicalId(it)) }.toMap()

        val ncards = estCounty(countyMvrStyles, input.countyStrataMap[countyName]!!, input.countyTabsAllContests()[countyName]!!, show)
        val cardStyles = countyMvrStyles.map { mvrStyle ->
            val ids = mvrStyle.contests.map { contestIds[it]!! }.sorted()
            EstMvrStyle(
                county = countyName,
                name = "mvrStyle${mvrStyle.id}",
                id = mvrStyle.id,
                possibleContests = ids.toIntArray(),
                hasExactContests = true,
                mvrCards = mvrStyle.cardCount()
            ).setNcards(ncards * mvrStyle.cardCount())
        }
        var totalCards = cardStyles.sumOf { it.ncards() }
        if (totalCards < countyCardCount) {
            // println("$totalCards != $countyCardCount")
            var styleIdx = 0
            while (totalCards < countyCardCount) {
                if (styleIdx == cardStyles.size) styleIdx = 0
                cardStyles.get(styleIdx).ncards++
                styleIdx++
                totalCards++
            }
        } else if (totalCards > countyCardCount) {
            // println("$totalCards != $countyCardCount")
            var styleIdx = 0
            while (totalCards > countyCardCount) {
                if (styleIdx == cardStyles.size) styleIdx = 0
                cardStyles.get(styleIdx).ncards--
                styleIdx++
                totalCards--
            }
        }

        require(cardStyles.sumOf { it.ncards() } == countyCardCount)
        return cardStyles
    }


    fun estCounty(styles: List<MvrStyle>, stratum: Stratum, tabs: Map<String, TabulateCounty>, show: Boolean = false): Int {
        println(stratum)
        // data class Rake(val contests: List<String>, val tabs: Map<String, Int>, val styles: List<MvrStyle>) {
        val contests = styles.map { it.contests.toList() }.flatten().toSet().toList().sorted()
        val rake = Rake(contests, tabs.mapValues { it.value.sumVotes() }, styles)

        val ncards = rake.ncards(1) // how many each factor gives us
        val need = stratum.population / ncards // round down
        if (show) {
            println("need = $need to get ${rake.ncards(need)}")
            val diffs = rake.compute(need)
            println("undervotes")
            diffs.forEachIndexed { idx, it ->
                val name = contests.get(idx)
                val votes = tabs[name]?.sumVotes() ?: 1
                val pct = 100.0 * it / votes.toDouble()
                println("$it out of ${votes} pct = $pct contest = $name")
            }
            println()
        }
        return need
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
}

data class EstMvrStyle(
    val county: String,
    val name: String,
    val id: Int,
    val possibleContests: IntArray,      // the list of possible contests.
    val hasExactContests: Boolean,
    val mvrCards: Int,
) : StyleIF {
    val maxId = possibleContests.maxOrNull() ?: 1
    val bitset: BitSet
    var ncards = 0

    init {
        bitset = BitSet(maxId)
        possibleContests.forEach { bitset.set(it) }
    }

    fun setNcards(ncards:Int): EstMvrStyle {
        this.ncards = ncards
        return this
    }

    // override fun county() = county
    override fun name() = name
    override fun id() = Pair(county, id)
    override fun possibleContests() = possibleContests
    override fun hasExactContests() = hasExactContests
    override fun ncards() = ncards

    override fun hasContest(contestId: Int) = bitset.get(contestId) // optimize bottleneck
}
