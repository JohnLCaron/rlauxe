package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.betting.estRiskStandardBet
import org.cryptobiotic.rlauxe.co.auditcenter.ContestSelection
import org.cryptobiotic.rlauxe.estimate.makeHistogram
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecord.Companion.read
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.rlaplots.ScaleType
import org.cryptobiotic.rlauxe.rlaplots.genericPlotter
import org.cryptobiotic.rlauxe.rlaplots.genericScatter
import org.cryptobiotic.rlauxe.rlaplots.plotDoubleHistogram
import org.cryptobiotic.rlauxe.rlaplots.plotDoubleHistogram2
import org.cryptobiotic.rlauxe.rlaplots.plotHistogram
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Locations.plotsDir
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.calcDecilesFromInt
import org.cryptobiotic.rlauxe.util.calcHistogram
import org.cryptobiotic.rlauxe.util.dfn
import org.jetbrains.kotlinx.kandy.letsplot.settings.Symbol
import org.jetbrains.kotlinx.kandy.util.color.Color
import kotlin.test.Test

// show incremental costs of including close contests
// first run in viewer to set up the include flags and risk levels; run "Resample" to write to audit record
class CoSimPlot {

    @Test
    fun makeCoSimNmvrPlot() {
        val topdir = "$plotsDir/corla/sim2020"
        val fileinp = "$topdir/sim2020.100.csv"
        val name = "sim2020"

        val coSimResults: Map<Double, List<CoSimResult>> = CoSimResult.readFromFile(fileinp).groupBy { it.error }

        val allPlotData = mutableListOf<NmvrData>()

        coSimResults.forEach { (error, results) ->
            val cat = "${dfn(100 * error, 2)}%"
            val sresults = results.sortedBy { it.nmvrs }
            sresults.forEachIndexed { idx, coSimResult ->
                allPlotData.add(NmvrData(idx + 1, coSimResult.nmvrs, cat))
            }
        }

        val title = "Colorado2020G simulated nmvrs by error rate"
        val subtitle = "optimal rms sampling"
        val scaleType = ScaleType.Linear
        val writeFile = "$topdir/$name.$scaleType"

        genericPlotter(
            titleS = title,
            subtitleS = subtitle,
            writeFile = writeFile,
            scaleType = scaleType,
            data = allPlotData,
            xname = "trials, sorted by nmvrs", xfld = { it.xval.toDouble() },
            yname = "nmvrs", yfld = { it.nmvrs.toDouble() },
            catName = "error rate", catfld = { it.cat },
            addPoints = true,
            //addHLineAt = corlaNmvrs.toDouble(),
            //addVLineAt = corlaSuccess.toDouble(),
        )
    }

    data class NmvrData(var xval: Int, val nmvrs: Int, val cat: String)

    /*
    fun makeNmvrPlot(writeFile: String, title: String, subtitle: String, data: List<NmvrData>, scaleType: ScaleType) {
        genericPlotter(
            titleS = title,
            subtitleS = subtitle,
            writeFile = writeFile,
            scaleType = scaleType,
            data = data,
            xname = "trials, sorted by nmvrs", xfld = { it.xval.toDouble() },
            yname = "nmvrs", yfld = { it.nmvrs.toDouble() },
            catName = "error rate", catfld = { it.cat },
            addPoints = true,
            //addHLineAt = corlaNmvrs.toDouble(),
            //addVLineAt = corlaSuccess.toDouble(),
        )
    } */

    @Test
    fun makeCoSimRiskPlot() {
        val topdir = "$plotsDir/corla/sim2020"
        val fileinp = "$topdir/risk.10.csv"
        val name = "risk"

        val riskResults: Map<Double, List<CoSimRiskResult>> = CoSimRiskResult.readFromFile(fileinp).groupBy { it.error }
        val ntrials = riskResults.values.first().size
        val ncontests = riskResults.values.first().first().riskByContest.size

        val wantKeys = listOf(0.0, 0.001, 0.003, 0.005)
        val selectedErrors = riskResults.filterKeys { it in wantKeys }

        val allPlotData = mutableListOf<RiskData>()

        selectedErrors.forEach { (error, trials) ->
            val cat = "${dfn(100 * error, 2)}%"
            val sums = DoubleArray(ncontests)
            trials.forEach { riskResult ->
                riskResult.riskByContest.forEachIndexed { idx, risk ->
                    sums[idx] += risk
                }
            }
            val means = sums.map { it / trials.size }.sorted()
            means.forEachIndexed { idx, meanRisk ->
                allPlotData.add(RiskData(idx + 1, meanRisk, cat))
            }
        }

        val title = "Colorado2020G measured risk for non-targeted contests"
        val subtitle = "optimal rms sampling, avg over $ntrials trials"
        val scaleType = ScaleType.LogLinear
        val writeFile = "$topdir/$name.scatter.$scaleType"

        val color = listOf(Color.RED, Color.GREEN, Color.YELLOW, Color.PURPLE)
        val colors = wantKeys.mapIndexed { idx, it -> Pair("${dfn(100 * it, 2)}%", color[idx]) }
        val symbols = wantKeys.mapIndexed { idx, it -> Pair("${dfn(100 * it, 2)}%", Symbol.CIRCLE_SMALL) }
        genericScatter(
            titleS = title,
            subtitleS = subtitle,
            writeFile = writeFile,
            data = allPlotData,
            catName = "error rate",
            xname = "contests", xfld = { it.id.toDouble() },
            yname = "risk", yfld = { it.meanRisk },
            catfld = { it.cat },
            scaleType = scaleType,
            symbols = symbols.toMap(),
            colors = colors.toMap(),
        )

        /* genericPlotter(
            titleS = title,
            subtitleS = subtitle,
            writeFile = writeFile,
            scaleType = scaleType,
            data = allPlotData,
            xname = "contests", xfld = { it.id.toDouble() },
            yname = "risk", yfld = { it.meanRisk },
            catName = "error rate", catfld = { it.cat },
            addPoints = false,
        ) */
    }

    // meanRisk over trials for each contest
    data class RiskData(val id: Int, val meanRisk: Double, val cat: String)


    @Test
    fun plotNmvrsHistogram() {
        val topdir = "$plotsDir/corla/sim2020"
        val fileinp = "$topdir/sim2020.100.csv"
        val name = "NmvrsNoErrors"
        val writeFile = "$topdir/$name"

        val allResults: Map<Double, List<CoSimResult>> = CoSimResult.readFromFile(fileinp).groupBy { it.error }
        val zeroResults = allResults[0.0]!!
        val nmvrs = zeroResults.map { it.nmvrs }

        plotHistogram(
            "Colorado2020G simulated nmvrs variance for error rate = 0",
            "Optimal rms sampling",
             writeFile = writeFile,
            "number of nmvrs needed",
            "ntrials",
            xvalues = nmvrs,
        )
    }

    data class Opp(val contestId: Int, val nmvrs: Int, val oppRisk: Double)

    @Test
    fun plotOpportunisticRisk() {
        val auditRecord = read("$cases/corla/2020")!! as CountyAuditRecord
        val auditRound = auditRecord.rounds.get(0)
        val contests = auditRound.contestRounds.filter{ !it.targeted }
        val opps = contests.map {
            val noerror = it.contestUA.minNoerror()!!
            val with = estRiskStandardBet(it.Npop, noerror, it.haveSampleSize)
            val without = estRiskStandardBet(it.Npop, noerror, it.auditorMaxMvrs)
            Opp(it.id, it.haveSampleSize - it.auditorMaxMvrs, without - with)
        }

        val plotSubdir = "$plotsDir/corla/2020"
        val oppNmvrs = opps.map { it.nmvrs }
        val writeFile = "$plotSubdir/oppNmvrs"
        plotHistogram(
            "Colorado2020G opportunistic mvrs for non-targeted contests",
            "Optimal rms sampling",
            writeFile = writeFile,
            xname = "opportunistic mvrs",
            yname = "ncontests",
            xvalues = oppNmvrs,
            binWidth = 1.0,
            binAlign = 0.0,
        )

        val writeFile2 = "$plotSubdir/oppNmvrsNZ"
        val oppNmvrsNonzero = oppNmvrs.filter { it > 0 }
        plotHistogram(
            "Colorado2020G opportunistic mvrs for non-targeted contests",
            "Optimal rms sampling",
            writeFile = writeFile2,
            xname = "opportunistic mvrs > 0",
            yname = "ncontests",
            xvalues = oppNmvrsNonzero,
            binWidth = 2.0,
            binAlign = 0.0,
        )
        println("${oppNmvrsNonzero.size} nonzero out of ${oppNmvrs.size}")

        val writeFile3 = "$plotSubdir/oppRisk"
        val oppRisk = opps.filter { it.nmvrs > 0 }.map { 100.0 * it.oppRisk }
        plotDoubleHistogram2(
            "Colorado2020G risk reduction by opportunistic mvrs",
            "Optimal rms sampling",
            writeFile = writeFile3,
            xname = "opportunistic risk deduction %",
            yname = "ncontests",
            xvalues = oppRisk,
            binWidth = 0.5,
            binAlign = 0.0,
        )
        println("${oppRisk.size} nonzero out of ${opps.size}")
    }

}