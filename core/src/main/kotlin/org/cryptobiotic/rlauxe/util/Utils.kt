package org.cryptobiotic.rlauxe.util

import java.security.SecureRandom
import kotlin.enums.EnumEntries
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

val currentVersion = "0.10.4.9" // TODO auto update

val secureRandom = SecureRandom.getInstanceStrong()!!
const val doublePrecision = 1.0e-8

fun doubleIsClose(a: Double, b: Double, rtol: Double=1.0e-5, atol:Double=1.0e-8): Boolean {
    //    For finite values, isclose uses the following equation to test whether
    //    two floating point values are equivalent.
    //
    //     absolute(`a` - `b`) <= (`atol` + `rtol` * absolute(`b`))

    val result =  abs(a - b) <= atol + rtol * abs(b)
    if (!result) {
        val t1 = abs(a - b)
        val t2 = abs(b)
        val t3 = atol + rtol * abs(b)
        print("")
    }
    return result
}

fun roundToClosest(x: Double) = round(x).toInt()
fun roundUp(x: Double) = ceil(x).toInt()
fun roundDown(x: Double) = floor(x).toInt()

fun listToMap(vararg names: String): Map<String, Int> {
    return names.mapIndexed { idx, value -> value to idx }.toMap()
}

fun listToMap(names: List<String>): Map<String, Int> {
    return names.mapIndexed { idx, value -> value to idx }.toMap()
}

fun margin2mean(margin: Double) = (margin + 1.0) / 2.0

fun mean2margin(mean: Double) = 2.0 * mean - 1.0
fun noerror(margin: Double, upper: Double) = 1.0 / (2.0 - margin / upper)
fun noerror2margin(noerror: Double, upper: Double) = upper * (2.0 - 1.0 / noerror)

// this is duplicated in PluralityAssorter.calcMarginFromRegVotes
fun calcReportedMargin(useVotes: Map<Int, Int>, Nc: Int, winner: Int, loser: Int): Double {
    val winnerVotes = useVotes[winner] ?: 0
    val loserVotes = useVotes[loser] ?: 0
    return if (Nc == 0) 0.0 else (winnerVotes - loserVotes) / Nc.toDouble()
}

fun df(d: Double?) = if (d==null) "N/A" else "%6.4f".format(d)
fun dfn(d: Double?, n: Int) = if (d==null) "N/A" else "%${n+2}.${n}f".format(d)
fun pfn(d: Double?, n: Int=4) = if (d==null) "N/A" else "%${n+2}.${n}f%%".format(100*d)
fun pfz(d: Double?, n: Int=1) = if (d==null) "N/A" else {
    val s = "%${n+2}.${n}f%%".format(100*d)
    val toks = s.split(".")
    var tok0: String = toks[0]
    if (tok0.length == 1) tok0 = "0${tok0}"
    "$tok0.${toks[1]}"
}

fun nfn(i: Int, n: Int) = "%${n}d".format(i)
fun nfz(i: Int, n: Int) = i.toString().padStart(n, '0')
fun sfn(s: String, n: Int) = "%${n}s".format(s)  // +right/-left justify in width n
fun trunc(s: String, n:Int) : String {
    if (s.length > abs(n)) return s.substring(0,abs(n))
    if (s.length < abs(n)) return sfn(s, n)
    return s
}

fun Double.sigfig(minSigfigs: Int = 4): String {
    val df = "%.${minSigfigs}G".format(this)
    return if (df.startsWith("0.")) df.substring(1) else df
}

fun MutableMap<Int, Int>.mergeReduce(others: List<Map<Int, Int>>) =
    others.forEach { other -> other.forEach { merge(it.key, it.value) { a, b -> a + b } } }

fun MutableMap<String, Int>.mergeReduceS(others: List<Map<String, Int>>) =
    others.forEach { other -> other.forEach { merge(it.key, it.value) { a, b -> a + b } } }

fun <T : Enum<T>> enumValueOf(name: String, entries: EnumEntries<T>): T? {
    for (status in entries) {
        if (status.name.lowercase() == name.lowercase()) return status
    }
    return null
}

fun compareMaps(map1: Map<String, Any>, map2: Map<String, Any>, show: Boolean = false, name1: String = "map1", name2: String = "map2"): Boolean {
    var allOk = true
    map1.forEach { (id1, val1) ->
        val val2 = map2[id1]
        if (val2 == null) println(" $name2 doesnt have '${id1}' from $name1")
        else if (val1 != val2) println(" for $id1 values differ: '$val1' !=  $val2")
        else if (show) println("$val1 == $val2")
        allOk = allOk && (val1 == val2)
    }
    map2.forEach { (id2, val2) ->
        val val1 = map1[id2]
        if (val1 == null) println(" $name1 doesnt have '${id2}' from $name2")
        else if (val1 != val2) println(" for $id2 values differ: '$val1' !=  $val2")
        else if (show) println("$val1 == $val2")
        allOk = allOk && (val1 == val2)
    }
    return allOk
}

fun findDiscreteMaximum(low: Int, high: Int, f: (Int) -> Double): Int {
    var left = low
    var right = high

    while (left < right) {
        val mid = left + (right - left) / 2

        // Compare mid with the next element to see the trend
        if (f(mid) < f(mid + 1)) {
            // Slope is up: peak is to the right
            left = mid + 1
        } else {
            // Slope is down: mid could be peak, or peak is to the left
            right = mid
        }
    }
    return left // Returns the integer input that maximizes the function
}

fun set2InSet1(set1: Set<Int>, set2: Set<Int>, name1: String = "canonical1", name2: String = "canonical2"): Boolean {
    var missed = false
    val set21 = set2 - set1
    if (set21.isNotEmpty()) {
        println("$name2 missing in $name1")
        set21.forEach{println("  $it")}
        missed = true
    }
    return missed
}






