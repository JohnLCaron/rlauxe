package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.rlaplots.ScaleType
import org.cryptobiotic.rlauxe.rlaplots.genericPlotter
import org.cryptobiotic.rlauxe.util.Locations.plotsDir
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.dfn
import kotlin.test.Test

// show incremental costs of including close contests
// first run in viewer to set up the include flags and risk levels; run "Resample" to write to audit record
class CoSimPlot {
    val name = "Corla2020Marginal"
    val corlaNmvrs = 8162
    val corlaSuccess = 353
    val risk = .04

    @Test
    fun makeCoSimNmvrPlot() {
        val topdir = "$plotsDir/corla/sim2020"
        val fileinp = "$topdir/sim2020.csv"
        val name = "sim2020"

        val coSimResults: Map<Double, List<CoSimResult>> = CoSimResult.readFromFile(fileinp).groupBy { it.error }

        val allPlotData = mutableListOf<NmvrData>()

        coSimResults.forEach { (error, results) ->
            val cat = "${dfn(100*error, 2)}%"
            val sresults = results.sortedBy { it.nmvrs }
            sresults.forEachIndexed { idx, coSimResult ->
                allPlotData.add(NmvrData(idx+1, coSimResult.nmvrs, cat ))
            }
        }

        val title = "Colorado2020G simulated nmvrs by error rate"
        val subtitle = "optimal rms sampling"
        val scaleType = ScaleType.LogLinear
        val writeFile = "$topdir/$name"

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
    fun makeCoSimRmsPlot() {
        val topdir = "$plotsDir/corla/sim2020"
        val fileinp = "$topdir/sim2020.csv"
        val name = "rms"

        val coSimResults: Map<Double, List<CoSimResult>> = CoSimResult.readFromFile(fileinp).groupBy { it.error }

        val allPlotData = mutableListOf<RmsData>()

        coSimResults.forEach { (error, results) ->
            val cat = "${dfn(100*error, 2)}%"
            val welford = Welford()
            results.forEach { welford.update(it.rmsRisk) }
            allPlotData.add(RmsData(error, welford.mean, "ever"))
        }
        val ntrials = coSimResults.values.first().size

        val title = "Colorado2020G measured risk, RMS over non-targeted contests"
        val subtitle = "optimal rms sampling, ntrials = $ntrials"
        val scaleType = ScaleType.Linear
        val writeFile = "$topdir/$name"

        genericPlotter(
            titleS = title,
            subtitleS = subtitle,
            writeFile = writeFile,
            scaleType = scaleType,
            data = allPlotData,
            xname = "error rate %", xfld = { 100 * it.error },
            yname = "RMS risk", yfld = { it.rms },
            catName = "what", catfld = { it.cat },
            addPoints = true,
        )
    }

    data class RmsData(var error: Double, val rms: Double, val cat: String)

}