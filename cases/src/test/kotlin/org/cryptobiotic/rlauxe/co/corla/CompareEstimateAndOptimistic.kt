package org.cryptobiotic.rlauxe.co.corla

import org.cryptobiotic.rlauxe.corla.estimateCorla
import org.cryptobiotic.rlauxe.corla.optimistic
import kotlin.test.Test

class CompareEstimateAndOptimistic {
    val riskLimit = 0.05
    val gamma = 1.03905

    @Test
    fun optimistic() {
        runOptimistic(0.05, 2)
    }

    @Test
    fun estimate() {
        runEstimate(0.05, 2)
    }

    @Test
    fun compareCorlaAndOptimal() {
        compareEstimateAndOptimistic(0.05)
        compareEstimateAndOptimistic(0.01)
        compareEstimateAndOptimistic(0.005)
    }


    fun compareEstimateAndOptimistic(dilutedMargin: Double) {
        println("margin=$dilutedMargin")

        repeat(5) {
            compareEstimateAndOptimistic(dilutedMargin, it, it, it, it)
        }

        /*    compareCorlaAndOptimal(dilutedMargin,1, 0, 0, 0)
    compareCorlaAndOptimal(dilutedMargin,10, 0, 0, 0)
    compareCorlaAndOptimal(dilutedMargin,100, 0, 0, 0)

    compareCorlaAndOptimal(dilutedMargin,0, 1, 0, 0)
    compareCorlaAndOptimal(dilutedMargin,0, 10, 0, 0)
    compareCorlaAndOptimal(dilutedMargin,0, 100, 0, 0)

    compareCorlaAndOptimal(dilutedMargin,0, 0, 1, 0, )
    compareCorlaAndOptimal(dilutedMargin,0, 0,10, 0, )
    compareCorlaAndOptimal(dilutedMargin,0, 0,100, 0, )

    compareCorlaAndOptimal(dilutedMargin,0, 0, 0, 1, )
    compareCorlaAndOptimal(dilutedMargin,0, 0, 0, 10, )
    compareCorlaAndOptimal(dilutedMargin,0, 0, 0, 100,)

    compareCorlaAndOptimal(dilutedMargin,1, 1, 1, 1, )
    compareCorlaAndOptimal(dilutedMargin,5, 5, 5, 5, )
    compareCorlaAndOptimal(dilutedMargin,10, 10, 10, 10, )
    compareCorlaAndOptimal(dilutedMargin,50, 50, 50, 50, )
    compareCorlaAndOptimal(dilutedMargin,100, 100, 100, 100,)

    compareCorlaAndOptimal(dilutedMargin,1, 10, 11, 12, )
    compareCorlaAndOptimal(dilutedMargin,10, 11, 12, 13, )
    compareCorlaAndOptimal(dilutedMargin,100, 110, 111, 99,) */
        println()
    }

    fun runEstimate(dilutedMargin: Double, nerr: Int): Int {
            return estimateCorla(
                riskLimit,
                dilutedMargin,
                gamma,
                twoOver = nerr,
                oneOver = nerr,
                oneUnder = nerr,
                twoUnder = nerr,
            )
    }

    fun runOptimistic(dilutedMargin: Double, nerr: Int): Double {
        return optimistic(
            riskLimit,
            dilutedMargin,
            gamma,
            twoOver = nerr,
            oneOver = nerr,
            oneUnder = nerr,
            twoUnder = nerr,
        )
    }

    fun compareEstimateAndOptimistic(
        dilutedMargin: Double,
        twoOver: Int,
        oneOver: Int,
        oneUnder: Int,
        twoUnder: Int, ) {



        val estimate = estimateCorla(
            riskLimit,
            dilutedMargin,
            gamma,
            twoOver = twoOver,
            oneOver = oneOver,
            oneUnder = oneUnder,
            twoUnder = twoUnder,
        )

        val optimistic = optimistic(
            riskLimit,
            dilutedMargin,
            gamma,
            twoOver = twoOver,
            oneOver = oneOver,
            oneUnder = oneUnder,
            twoUnder = twoUnder,
        )

        println("dilutedMargin=$dilutedMargin errors=$twoOver -> $estimate - $optimistic = ${estimate - optimistic}")
    }
}