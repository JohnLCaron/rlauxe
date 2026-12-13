package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.audit.ContestRound
import org.cryptobiotic.rlauxe.betting.estRiskStandardBet
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.rlaplots.ScaleType
import org.cryptobiotic.rlauxe.rlaplots.genericScatter
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Locations.plotsDir
import org.cryptobiotic.rlauxe.util.Locations.testdataDir
import org.cryptobiotic.rlauxe.util.Quantiles.percentiles
import org.jetbrains.kotlinx.kandy.letsplot.settings.Symbol
import org.jetbrains.kotlinx.kandy.util.color.Color
import kotlin.io.path.Path
import kotlin.test.Test
import kotlin.test.assertNotNull

class CompareCorlaSampling {
    val election = "Co2020"
    val name = listOf("Targeted", "TargetImportant", "MatchSamples")
    val rlauxeNmvrs = listOf(4222, 6218, 8117)
    val rlauxeSuccess = listOf(355)
    val rlauxeTarget = listOf(66, 233, 485)
    val useIndex=2

    val corlaNmvrs = 8162
    val corlaTarget = 66
    val corlaSuccess = "326 out of 663" // ??
    val risk = .04

    @Test
    fun corlaAttainedRisk() {
        val dirName = "$plotsDir/corla/2020"
        validateOutputDir(Path(dirName))

        val consistentData = calcRlauxeRisk("$cases/corla/2020", "style")
        val uniformData = calcCorlaRisk("$cases/corla/2020", "corla")
        val uniformMap = uniformData.associateBy { it.contestId }

        val plotData = mutableListOf<PlotData>()
        consistentData.forEach { it ->
            val uniform = uniformMap[it.contestId]
            if (uniform != null) {
                plotData.add(it.copy( estRisk = (uniform.estRisk - it.estRisk) ))
            }
        }

        val percentiles = mutableListOf<PercentileData>()

        val urisks = uniformData.map { it.estRisk }
        repeat(101) { pct ->
            val wtf: Double = percentiles().index(pct).compute(*urisks.toDoubleArray())
            //println("percent=$pct = $wtf")
            percentiles.add(PercentileData(pct.toDouble(), wtf, "corla"))
        }

        val crisks = consistentData.map { it.estRisk }
        repeat(101) { pct ->
            val wtf: Double = percentiles().index(pct).compute(*crisks.toDoubleArray())
            //println("percent=$pct = $wtf")
            percentiles.add(PercentileData(pct.toDouble(), wtf, name[useIndex]))
        }

        val title = "$election percentiles of contests' measured risk for varying targets"
        val subtitle = "Corla uses $corlaNmvrs samples, Rlauxe uses ${rlauxeNmvrs[useIndex]} samples"

        plotCumulRisk(
            writeFile = "$dirName/${name[useIndex]}",
            title=title,
            subtitle=subtitle,
            percentiles,
            ScaleType.Linear
        )
    }

    /*fun calcRlauxeRisk(location: String, cat: String): List<PlotData> {
        val countyAudit = AuditRecord.read(location) as AuditRecord
        assertNotNull(countyAudit)

        val (contestRounds, nmvr) = countyAudit.contestRounds()

        val plotData = mutableListOf<PlotData>()
        contestRounds.values.forEach { contestRound ->
            val minAssertion = contestRound.contestUA.minClcaAssertion()
            if (minAssertion != null) {
                val margin = minAssertion.assorter.dilutedMargin()
                val noerror = minAssertion.noerror
                val haveMvrs = contestRound.haveSampleSize
                val estRisk = estRiskStandardBet(contestRound.Npop, noerror, haveMvrs)
                plotData.add(PlotData(contestRound.id, margin, estRisk, cat))
            }
        }
        return plotData
    } */

    fun calcRlauxeRisk(location: String, cat: String): List<PlotData> {
        val countyAudit = AuditRecord.read(location) as AuditRecord
        assertNotNull(countyAudit)

        var count = 0
        var countUnder = 0

        val plotData = mutableListOf<PlotData>()
        countyAudit.contests.forEach { contestUA ->
            val measuredRisk = countyAudit.contestMeasuredRisk(contestUA) ?: 1.0
            val margin = contestUA.minMargin() ?: 1.0
            plotData.add(PlotData(contestUA.id, margin, measuredRisk, cat))
            if (measuredRisk <= .04) countUnder++
            count++
        }
        println("calcRlauxeRisk $countUnder out of $count")
        return plotData
    }

    fun calcCorlaRisk(location: String, cat: String): List<PlotData> {
        val countyAudit = AuditRecord.read(location)
        assertNotNull(countyAudit)

        var count = 0
        var countUnder = 0

        val plotData = mutableListOf<PlotData>()
        countyAudit.contests.forEach { contestUA ->
            val haveMvrss = contestUA.contest.info().metadata.get("StrataNmvrs")?.toInt() ?: 1
            val marginInVotes = contestUA.contest.info().metadata.get("CORLAmarginInVotes")?.toInt()  ?: 0
            val strataSize = contestUA.contest.info().metadata.get("CORLAstrataNcards")?.toInt() ?: 1
            val margin = marginInVotes / strataSize.toDouble()
            // fun estRiskStandardBet(voteDiff: Int, Npop: Int, upper: Double, nsamples: Int, ): Double {
            val estRisk = estRiskStandardBet(marginInVotes, strataSize, 1.0, haveMvrss)
            plotData.add(PlotData(contestUA.id, margin, estRisk, cat))

            if (estRisk <= .04) countUnder++
            count++
        }
        println("calcCorlaRisk $countUnder out of $count")

        return plotData
    }


//////////////////////////////////////////////////////////////////////////////////

    @Test
    fun corla24Sampling() {
        val name = "Corla24Sampling"
        val dirName = "$testdataDir/plots/corla/$name"
        validateOutputDir(Path(dirName))

        val consistentData = calcRlauxeRisk("$testdataDir/cases/corla/consistent", "consistent")
        val uniformData = calcCorlaRisk("$testdataDir/cases/corla/uniform", "uniform")
        val uniformMap = uniformData.associateBy { it.contestId }

        val plotData = mutableListOf<PlotData>()
        consistentData.forEach { it ->
            val uniform = uniformMap[it.contestId]
            if (uniform != null) {
                plotData.add(it.copy( estRisk = (uniform.estRisk - it.estRisk) ))
            }
        }

        makePlot(name, dirName, plotData)
    }

}


data class PercentileData(val x: Double, val y: Double, val cat: String)

// data:  xvalue, yvalue, category name,


data class PlotData(val contestId: Int, val margin: Double, val estRisk: Double, val cat: String)

fun makePlot(name: String, dirName: String, data: List<PlotData>) {

    // add fake one to show the plot better
    // catPoints.add(NmvrPoint("OneAudit", 12, .001))

    val title = "$name estimated maximum risk"
    val subtitle = "consistent target contests only"
    val scaleType = ScaleType.Linear

    genericScatter(
        titleS = title,
        subtitleS = subtitle,
        writeFile="$dirName/${name}${scaleType.name}",
        data = data,
        xname = "noerror",
        yname = "risk (%)",
        catName = "sampling",
        xfld = { it.margin },
        yfld = { 100 * it.estRisk },
        catfld = { it.cat },
        scaleType=scaleType,
        symbols=mapOf(
            "consistent" to Symbol.CIRCLE_SMALL,
            "uniform" to Symbol.CIRCLE_SMALL,
        ),
        colors=mapOf(
            "consistent" to Color.RED,
            "uniform" to Color.LIGHT_BLUE,
        ),
    )
}