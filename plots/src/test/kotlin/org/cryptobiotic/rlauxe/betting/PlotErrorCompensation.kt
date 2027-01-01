package org.cryptobiotic.rlauxe.betting

import org.cryptobiotic.rlauxe.corla.estimateCorla
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.rlaplots.ScaleType
import org.cryptobiotic.rlauxe.rlaplots.genericPlotter
import org.cryptobiotic.rlauxe.util.Locations
import org.cryptobiotic.rlauxe.util.df
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.doubleIsClose

import kotlin.test.Test
import kotlin.io.path.Path
import kotlin.math.ln

class PlotErrorCompensation() {
    val dirName = "${Locations.plotsDir}/betting/errorComp"
    val margins = listOf(.005, .006, .008, .01, .0125, .015, .02, .03, .04, .05, .06, .07, .08, .10)

    @Test
    fun plotCompByLamda() {
        val nsteps = 50
        val upper = 1.0
        val taus = Taus(upper)

        val results = mutableListOf<BettingPayoffRatio>()
        val margin = .01
        val noerror = 1 / (2 - margin / upper)
        repeat(nsteps) { step ->
            val lamda = (step + 1) * 2.0 / nsteps   // 1.9 is the arbitrary upper limit for plotting lamda
            val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

            // how many noerror do we need to offset one error?
            // payoffNoerror^n = payoffError
            // n = ln(payoffError) / ln(payoffNoerror)

            taus.namesNoErrors().forEach { tauName ->
                val tauValue = taus.valueOf(tauName)!!
                val payoffErr = 1.0 + lamda * (noerror * tauValue - 0.5)
                val samplesToCompensate = -ln(payoffErr) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tauValue)
                if (!ntau.isInfinite()) {  // tau = 0, lamda = 2
                    if (!doubleIsClose(ntau, samplesToCompensate))
                        print("HEY")
                    results.add(BettingPayoffRatio(cat = tauName, payoffRatio = ntau, lamda = lamda))
                }
            }
        }

        plotByLamda(results, "byLamda", "upper=$upper margin=$margin")
    }

    fun plotByLamda(data: List<BettingPayoffRatio>, name: String, subtitle: String) {
        validateOutputDir(Path(dirName))

        genericPlotter(
            "samples needed to compensate for one error",
            subtitle,
            "$dirName/$name",
            data,
            xname="lamda", xfld = { it.lamda },
            yname="samplesToCompensate", yfld = { it.payoffRatio },
            catName="tau", catfld = { it.cat },
        )
    }

    @Test
    fun plotCompByMargin() {
        val lamda = 2.0 / 1.03905 // stdBet
        val upper = 1.0
        val taus = Taus(upper)

        val results = mutableListOf<BettingPayoffRatio>()
        margins.forEach { margin ->
            val noerror = 1 / (2 - margin / upper)
            val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

            taus.namesNoErrors().forEach { tauName ->
                val tauValue = taus.valueOf(tauName)!!
                val payoffErr = 1.0 + lamda * (noerror * tauValue - 0.5)
                val samplesToCompensate = -ln(payoffErr) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tauValue)
                if (!doubleIsClose(ntau, samplesToCompensate))
                    print("HEY")
                results.add(BettingPayoffRatio(cat=tauName, payoffRatio=samplesToCompensate, lamda=lamda, margin=margin))  }
        }

        plotByMargin(results, "byMargin", "upper=$upper lamda=${df(lamda)}", scale = ScaleType.Linear)
    }

    @Test
    fun plotCompByUpper10() {
        val lamda = 2.0 / 1.03905 // stdBet
        val upper = 10.0
        val taus = Taus(upper)

        val results = mutableListOf<BettingPayoffRatio>()
        margins.forEach { margin ->
            val noerror = 1 / (2 - margin / upper)
            val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

            taus.namesNoErrors().forEach { tauName ->
                val tauValue = taus.valueOf(tauName)!!
                val payoffErr = 1.0 + lamda * (noerror * tauValue - 0.5)
                val samplesToCompensate = -ln(payoffErr) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tauValue)
                if (!doubleIsClose(ntau, samplesToCompensate))
                    print("HEY")
                results.add(BettingPayoffRatio(cat=tauName, payoffRatio=samplesToCompensate, lamda=lamda, margin=margin))  }
        }

        plotByMargin(results, "byUpper10", "upper=$upper (Above 5% Threshold) lamda=${df(lamda)}", scale = ScaleType.Linear)
    }

    @Test
    fun plotCompByUpper2() {
        val lamda = 2.0 / 1.03905 // stdBet
        val upper = 2.0
        val taus = Taus(upper)

        val results = mutableListOf<BettingPayoffRatio>()
        margins.forEach { margin ->
            val noerror = 1 / (2 - margin / upper)
            val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

            taus.namesNoErrors().forEach { tauName ->
                val tauValue = taus.valueOf(tauName)!!
                val payoffErr = 1.0 + lamda * (noerror * tauValue - 0.5)
                val samplesToCompensate = -ln(payoffErr) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tauValue)
                if (!doubleIsClose(ntau, samplesToCompensate))
                    print("HEY")
                results.add(BettingPayoffRatio(cat=tauName, payoffRatio=samplesToCompensate, lamda=lamda, margin=margin))  }
        }

        plotByMargin(results, "byUpper2", "upper=$upper lamda=${df(lamda)}", scale = ScaleType.Linear)
    }

    @Test
    fun plotCompByUpperUnder1() {
        val lamda = 2.0 / 1.03905 // stdBet
        val upper = .526
        val taus = Taus(upper)

        val results = mutableListOf<BettingPayoffRatio>()
        margins.forEach { margin ->
            val noerror = 1 / (2 - margin / upper)
            val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

            taus.namesNoErrors().forEach { tauName ->
                val tauValue = taus.valueOf(tauName)!!
                val payoffErr = 1.0 + lamda * (noerror * tauValue - 0.5)
                val samplesToCompensate = -ln(payoffErr) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tauValue)
                if (!doubleIsClose(ntau, samplesToCompensate))
                    print("HEY")
                results.add(BettingPayoffRatio(cat=tauName, payoffRatio=samplesToCompensate, lamda=lamda, margin=margin))  }
        }

        plotByMargin(results, "byUpperUnder1", "upper=$upper (Below 5% Threshold) lamda=${df(lamda)}", scale = ScaleType.Linear)
    }

    fun plotByMargin(data: List<BettingPayoffRatio>, name: String, subtitle: String, scale: ScaleType = ScaleType.Linear) {
        validateOutputDir(Path(dirName))

        genericPlotter(
            "samples needed to compensate for one error",
            subtitle,
            "$dirName/$name",
            data,
            xname="margin", xfld = { it.margin },
            yname="samplesToCompensate", yfld = { it.payoffRatio },
            catName="tau", catfld = { it.cat },
            scaleType=scale,
        )
    }

    @Test
    fun plotCorlaCompByMargin() {
        val gamma = 1.03905
        val lamda = 2.0 / gamma // stdBet
        val upper = 1.0
        val taus = Taus(upper)
        val N = 100_000

        val results = mutableListOf<BettingPayoffRatio>()
        margins.forEach { margin ->

            taus.namesNoErrors().forEach { tauName ->
                var twoOver = 0
                var oneOver = 0
                var oneUnder = 0
                var twoUnder = 0

                when (tauName) {
                    "p2o" -> twoOver = 1
                    "p1o" -> oneOver = 1
                    "p1u" -> oneUnder = 1
                    "p2u" -> twoUnder = 1
                }

                val sampleNoError = estimateCorla(risk, margin, gamma)
                val sampleOneError = estimateCorla(risk, margin, gamma, twoOver=twoOver,  oneOver=oneOver,  oneUnder=oneUnder,  twoUnder=twoUnder, )
                val samplesToCompensate = sampleOneError - sampleNoError

                results.add(BettingPayoffRatio(cat=tauName, payoffRatio=samplesToCompensate.toDouble(), lamda=lamda, margin=margin))
            }
        }

        plotByMargin(results, "Corla", "upper=$upper lamda=${df(lamda)}", scale = ScaleType.Linear)
    }

    // fun pValueApproximation(
    //    n: Int, // n = auditedBallots the number of ballots audited so far
    //    dilutedMargin: Double, // probably minimum margin of the contest's assertions,
    //    gamma: Double,  // “inflator” γ > 1; same purpose as MaxRisk I think. Corla uses 1.03905.
    //    p2o: Int, // twoOver
    //    p1o: Int, // oneOver
    //    p1u: Int = 0, // oneUnder
    //    p2u: Int = 0, // twoUnder
    //)

    @Test
    fun plotPhantomsByUpper() {
        val lamda = 2.0 / 1.03905 // stdBet
        val uppers = listOf(.526, 1.0, 10.0)

        val results = mutableListOf<BettingPayoffRatio>()
        uppers.forEach { upper ->
            margins.forEach { margin ->
                //   phantom-phantom tau= 0.7143 ' 1-1/2u' (oth-los) = (pha-pha)
                val tau = 1-1/(2*upper)
                val noerror = 1 / (2 - margin / upper)
                val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

                val payoffPhantom = 1.0 + lamda * (tau*noerror - 0.5)
                val samplesToCompensate = -ln(payoffPhantom) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tau)
                if (!doubleIsClose(ntau, samplesToCompensate))
                    print("HEY")

                results.add(
                    BettingPayoffRatio(
                        cat = dfn(upper, 3),
                        payoffRatio = samplesToCompensate,
                        margin = margin
                    )
                )
            }
        }

        plotWithUpper(results, "phantomByUpper", "lamda=${df(lamda)} tau=(oth-los), eg cvr and mvr are both phantoms", scale = ScaleType.Linear)
    }

    @Test
    fun plotPhantomMvr() {
        val lamda = 2.0 / 1.03905 // stdBet
        val uppers = listOf(.526, 1.0, 10.0)

        val results = mutableListOf<BettingPayoffRatio>()
        uppers.forEach { upper ->
            margins.forEach { margin ->
                val tau = 0.0
                val noerror = 1 / (2 - margin / upper)
                val payoffNoerror = 1.0 + lamda * (noerror - 0.5)

                val payoffPhantom = 1.0 + lamda * (tau*noerror - 0.5)
                val samplesToCompensate = -ln(payoffPhantom) / ln(payoffNoerror)

                val (n, ntau) = calcNtau(lamda, noerror, tau)
                if (!doubleIsClose(ntau, samplesToCompensate))
                    print("HEY")

                results.add(
                    BettingPayoffRatio(
                        cat = dfn(upper, 3),
                        payoffRatio = samplesToCompensate,
                        margin = margin
                    )
                )
            }
        }

        plotWithUpper(results, "phantomMvr", "lamda=${df(lamda)} cvr is winner and mvr is phantom", scale = ScaleType.Linear)
    }


    fun plotWithUpper(data: List<BettingPayoffRatio>, name: String, subtitle: String, scale: ScaleType = ScaleType.Linear) {
        validateOutputDir(Path(dirName))

        genericPlotter(
            "samples needed to compensate for one phantom",
            subtitle,
            "$dirName/$name",
            data,
            xname="margin", xfld = { it.margin },
            yname="samplesToCompensate", yfld = { it.payoffRatio },
            catName="upper", catfld = { it.cat },
            scaleType=scale,
        )
    }

}

data class BettingPayoffRatio(
    val cat: String,
    val payoffRatio: Double,
    val lamda: Double = 0.0,
    val margin: Double = 0.0,
    val noerror: Double = 0.0,
)

data class SampleSize(val nsamples: Double, val n_tau: Double)

// return n_tau = How many "noerror" samples are equivilent to a single sample whose assort value = tau * noerror ?
// return sample size = How many "noerror" samples are needed to reach the risk limit?
fun calcNtau(bet: Double, noerror: Double, tau: Double, risk: Double = .05): SampleSize {

    //    payoff_noerror = (1 + λ * (noerror − 1/2))  ;  (µ_i is approximately 1/2)
    //    payoff_tau = (1 + λ * (tau * noerror − 1/2))

    // How many "noerror" samples are equivilent to a single sample whose assort value = tau * noerror ?
    //    payoff_noerror^n_tau * payoff_tau = 1.0 (eq 1)
    //    n_tau = -ln(payoff_tau) / ln(payoff_noerror)

    val payoff_tau = 1 + bet * (tau * noerror - 0.5)
    val payoff_noerror = 1 + bet * (noerror - 0.5)
    val n_tau = -ln(payoff_tau) / ln(payoff_noerror)
    val n = ln(1/risk) / ln(payoff_noerror)
    return SampleSize(n, n_tau)
}

/*
// payoff vs margin, categories upper
class PayoffVsMargin {
    val dirName = "$testdataDir/plots/betting/payoffVsMargin"

    @Test
    fun payoffVsMargin() {
        val uppers = listOf(10.0, 2.5, 1.0, .7, .526)
        val margins = listOf(.002, .004, .006, .008, .01, .012, .016, .02, .03, .04, .05, .06, .07, .08, .10)
        val results = mutableListOf<BettingPayoff>()
        val lamda = 1.8

        margins.forEach { margin ->
            uppers.forEach { upper ->

                val noerror = 1 / (2 - margin / upper)
                val payoff = 1.0 + lamda * (noerror - 0.5)

                results.add(BettingPayoff(dfn(upper,3), t = payoff, margin = margin))
            }
        }

        plotPayoffVsMargin(results, "payoffVsMargin", lamda, "")
    }

    fun plotPayoffVsMargin(data: List<BettingPayoff>, name: String, lamda: Double, subtitle: String, scale: ScaleType = ScaleType.Linear) {
        validateOutputDir(Path(dirName))

        genericPlotter(
            name,
            "lamda=$lamda $subtitle",
            "$dirName/$name",
            data,
            xname = "margin", xfld = { it.margin },
            yname = "payoff", yfld = { it.t },
            catName="tau", catfld = { it.cat },
            scaleType = scale
        )
    }


    @Test
    fun payoffVsMarginTaus() {
        val uppers = listOf(10.0, 2.5, 1.0, .7, .526)
        val margins = listOf(.002, .004, .006, .008, .01, .012, .016, .02, .03, .04, .05, .06, .07, .08, .10)
        val results = mutableListOf<BettingPayoff>()
        val lamda = 1.8

        val upper = 1.0
        val taus = Taus(upper)

        margins.forEach { margin ->
            uppers.forEach { upper ->
                taus.names().forEach { tauName ->

                    val tauValue = taus.valueOf(tauName)
                    val noerror = 1 / (2 - margin/upper)
                    val payoff = 1.0 + lamda * (tauValue * noerror - 0.5)

                    results.add(BettingPayoff(tauName, t = payoff, margin = margin, noerror = noerror))
                }
            }
        }

        val subtitle = "uppers=$uppers"

        payoffVsMarginTaus(results, "payoffVsMarginTaus", lamda, subtitle, ScaleType.Linear)
        plotPayoffVsNoerror(results, "payoffVsNoerrorTaus", lamda, subtitle, ScaleType.Linear)
    }

    fun payoffVsMarginTaus(data: List<BettingPayoff>, name: String, lamda: Double, subtitle: String, scale: ScaleType = ScaleType.Linear) {
        validateOutputDir(Path(dirName))

        genericPlotter(
            name,
            "lamda=$lamda $subtitle",
            "$dirName/$name",
            data,
            xname = "margin", xfld = { it.margin },
            yname = "payoff", yfld = { it.t },
            catName="tau", catfld = { it.cat },
            scaleType = scale
        )
    }

    fun plotPayoffVsNoerror(data: List<BettingPayoff>, name: String, lamda: Double, subtitle: String, scale: ScaleType = ScaleType.Linear) {
        validateOutputDir(Path(dirName))

        genericPlotter(
            name,
            "lamda=$lamda $subtitle",
            "$dirName/$name",
            data,
            xname = "noerror", xfld = { it.noerror },
            yname = "payoff", yfld = { it.t },
            catName="tau", catfld = { it.cat },
            scaleType = scale
        )
    }

}

*/