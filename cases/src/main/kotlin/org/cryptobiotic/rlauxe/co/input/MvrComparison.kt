package org.cryptobiotic.rlauxe.co.input

import org.cryptobiotic.rlauxe.co.auditcenter.MvrComparisonLine
import kotlin.text.appendLine

data class MvrComparisonResults(
    val countyMvrs: Map<String, List<MvrComparison>>, // both county and state samples that are from this county
    val mvrs: List<MvrComparison>, // all mvrs
    val stylesByCounty: List<CountyStylesFromMvrs> // all styles for each county
)

data class MvrComparison(val dbId: Int) {
    val lines = mutableListOf<MvrComparisonLine>()
    var auditReason = AuditReason.none  // set in makeCorlaStrata by matching with Corla prn sequence

    fun add(line: MvrComparisonLine) {
        lines.add(line)
        if (!validate()) {
            println("bad $line")
        }
    }

    fun validate(): Boolean {
        val firstLine = lines.first()
        lines.forEach {
            if (it.imprinted_id != firstLine.imprinted_id) return false
            if (it.county_name != firstLine.county_name) return false
            if (it.ballot_type != firstLine.ballot_type) return false
            if (it.cvr_id != firstLine.cvr_id) return false
        }
        return true
    }

    fun county() = lines.first().county_name
    fun imprintedId() = lines.first().imprinted_id
    fun ballotType() = lines.first().ballot_type

    fun contests() : Set<String> {
        val contests = mutableSetOf<String>()
        lines.forEach { contests.add(it.contest_name) }
        return contests
    }
}

data class CountyStylesFromMvrs(val countyName: String) {
    val styles = mutableMapOf<Set<String>, MvrStyle>()
    var cardCount = 0

    fun add(card:MvrComparison) {
        val contests = card.contests().toSet()
        val style = styles.getOrPut(contests) { MvrStyle(styles.size, contests) }
        style.cards.add(card.dbId)
        cardCount++
    }

    override fun toString()= buildString {
        append("'$countyName' has ${styles.size} styles cardCount=$cardCount")
    }

    fun show()= buildString {
        appendLine("'$countyName' has ${styles.size} styles cardCount=$cardCount")
        styles.values.forEach { appendLine("  $it")}
    }
}

// styles derived from mvr cards
data class MvrStyle(val id: Int, val contests: Set<String>) {
    // var cardCount = 0
    var cards = mutableListOf<Int>()
    fun cardCount() = cards.size

    override fun toString()= buildString {
        append("style $id has ${contests.size} contests cardCount=${cards.size}")
    }

    fun show(contestNameToId: Map<String, Int>, sort:Boolean = true): String {
        val contestIds = contests.map { contestNameToId[it]!! }
        val useIds = if (sort) contestIds.sorted() else contestIds
        return "  MvrStyle(${id}, contests=${useIds}, cards= ${cards}"
    }
}

// called from ElectionInput
fun makeMvrComparisons(lines: Iterator<MvrComparisonLine>): MvrComparisonResults {
    val cards = mutableMapOf<Int, MvrComparison>() // remove duplicate

    lines.forEach { line ->
        val card = cards.getOrPut(line.cvr_id) { MvrComparison(line.cvr_id) }
        card.add(line)
    }
    cards.values.forEach { card: MvrComparison -> card.validate() }

    // sort mvrs by County
    val countyMvrs = mutableMapOf<String, MutableList<MvrComparison>>()
    cards.values.forEach { mvr: MvrComparison ->
        val countyMvrs = countyMvrs.getOrPut(mvr.county()) { mutableListOf() }
        countyMvrs.add(mvr)
    }

    // create the CountyStyles; styles we can derive from the mvrs
    val stylesByCounty = mutableMapOf<String, CountyStylesFromMvrs>()
    cards.values.forEach { card: MvrComparison ->
        val countyStyles = stylesByCounty.getOrPut(card.county()) { CountyStylesFromMvrs(card.county()) }
        countyStyles.add(card)
    }

    return MvrComparisonResults(countyMvrs, cards.values.toList(), stylesByCounty.values.toList())
}
