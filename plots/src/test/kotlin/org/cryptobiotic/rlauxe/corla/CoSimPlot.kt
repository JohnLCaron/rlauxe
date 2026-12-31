package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.betting.estRiskStandardBet
import org.cryptobiotic.rlauxe.co.auditcenter.ContestSelection
import org.cryptobiotic.rlauxe.co.corla.estimateCorla
import org.cryptobiotic.rlauxe.estimate.makeHistogram
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecord.Companion.read
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.rlaplots.CatList
import org.cryptobiotic.rlauxe.rlaplots.ScaleType
import org.cryptobiotic.rlauxe.rlaplots.WorkflowResultsIO
import org.cryptobiotic.rlauxe.rlaplots.genericPlotter
import org.cryptobiotic.rlauxe.rlaplots.genericScatter
import org.cryptobiotic.rlauxe.rlaplots.plotDoubleHistogram
import org.cryptobiotic.rlauxe.rlaplots.plotDoubleHistogram2
import org.cryptobiotic.rlauxe.rlaplots.plotHistogram
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Locations.home
import org.cryptobiotic.rlauxe.util.Locations.plotsDir
import org.cryptobiotic.rlauxe.util.Quantiles.percentiles
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.calcDecilesFromInt
import org.cryptobiotic.rlauxe.util.calcHistogram
import org.cryptobiotic.rlauxe.util.calcPercentiles
import org.cryptobiotic.rlauxe.util.calcPercentilesFromInt
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.roundToClosest
import org.cryptobiotic.rlauxe.util.roundUp
import org.cryptobiotic.rlauxe.workflow.WorkflowResult
import org.jetbrains.kotlinx.kandy.letsplot.settings.Symbol
import org.jetbrains.kotlinx.kandy.util.color.Color
import kotlin.collections.groupBy
import kotlin.math.round
import kotlin.test.Test
import kotlin.test.assertNotNull

// show incremental costs of including close contests
// first run in viewer to set up the include flags and risk levels; run "Resample" to write to audit record
class CoSimPlot {
    val N = 100000
    val risk = .03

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

    data class DistData(val name: String, val dist:List<Double>)
    data class NmvrDData(var xval: Int, val nmvrs: Double, val cat: String)

    @Test
    fun makeCoSimNmvrDistributionsAll() {
        val name = "compareCorlaAndRlauxe"
        val dirName = "$plotsDir/corla/$name"
        val io = WorkflowResultsIO("$dirName/${name}.csv")
        val data: List<WorkflowResult> = io.readResults()
        val dataGrouped : Map<String, List<WorkflowResult>> = data.groupBy { (it.parameters["cat"]!! as String) } // type - errorRate

        val nmvrDData = dataGrouped.map { (name, results) ->
            val allList = results.map { it.dist }.flatten()
            val percentiles = calcPercentilesFromInt(allList).toList()
            percentiles.map { NmvrDData(it.first, it.second, name) }
        }.flatten()

        val title = "Colorado2020G mvr distribution by error rate"
        val subtitle = "optimal rms sampling, ntrials=100"
        val scaleType = ScaleType.LogLinear
        val writeFile = "$dirName/distributions"

        val order = dataGrouped.keys.toList().reversed()

        genericPlotter(
            titleS = title,
            subtitleS = subtitle,
            writeFile = writeFile,
            scaleType = scaleType,
            data = nmvrDData,
            xname = "percentiles", xfld = { it.xval.toDouble() },
            yname = "nmvrs", yfld = { it.nmvrs.toDouble() },
            catName = "error rate", catfld = { it.cat },
            addPoints = true,
            catOrdering = CatList(order)
        )
    }

    @Test
    fun makeCoSimDistError() {
        val name = "compareCorlaAndRlauxe"
        val dirName = "$plotsDir/corla/$name"
        val io = WorkflowResultsIO("$dirName/${name}.csv")
        val data: List<WorkflowResult> = io.readResults()
        val dataGrouped : Map<String, List<WorkflowResult>> = data.groupBy { (it.parameters["cat"]!! as String) } // type - errorRate

        val nmvrDData = dataGrouped.map { (name, results) ->
            val allList = results.map { it.dist }.flatten()
            val percentiles = calcPercentilesFromInt(allList).toList() // SUMS OVER MARGINS ...
            percentiles.map { NmvrDData(it.first, it.second, name) }
        }.flatten()

        for (errorRates in listOf(.0005, .001, .0015, .002)) {
            val fpct = dfn(100.0 * errorRates, 2)

            val useData = nmvrDData.filter { it.cat.contains(fpct) }
            val title = "Colorado2020G mvr distribution with error rate = $fpct"
            val subtitle = "optimal rms sampling, ntrials=100"
            val scaleType = ScaleType.LogLinear
            val writeFile = "$dirName/distribution$fpct"

            genericPlotter(
                titleS = title,
                subtitleS = subtitle,
                writeFile = writeFile,
                scaleType = scaleType,
                data = useData,
                xname = "percentiles", xfld = { it.xval.toDouble() },
                yname = "nmvrs", yfld = { it.nmvrs.toDouble() },
                catName = "error rate", catfld = { it.cat },
                addPoints = true,
                // catOrdering = CatList(order)
            )
        }
    }

    @Test
    fun makeCoSimDistErrorAndMargin() {
        val name = "compareCorlaAndRlauxe"
        val dirName = "$plotsDir/corla/$name"
        val io = WorkflowResultsIO("$dirName/${name}.csv")
        val data: List<WorkflowResult> = io.readResults()

        for (margin in listOf(.003, .004, .006, .009, .013, .02)) {
            val marginS = dfn(100.0 * margin, 1)

            val marginData = data.filter{ doubleIsClose(it.margin, margin, .0001)}
            // val dataGrouped : Map<String, List<WorkflowResult>> = marginData.groupBy { (it.parameters["cat"]!! as String) } // type - errorRate

            for (errorRates in listOf(.0005, .001, .0015, .002)) {
                val fpct = dfn(100.0 * errorRates, 2)

                val errorMarginData = marginData.filter {
                    val cat = it.parameters["cat"]!! as String
                    cat.contains(fpct)
                }
                val useData = mutableListOf<NmvrDData>()
                errorMarginData.forEach { work ->
                    val cat = work.parameters["cat"]!! as String
                    work.dist.sorted().forEachIndexed { idx, it -> useData.add(NmvrDData(idx, it.toDouble(), cat)) }
                }

                val title = "Colorado2020G mvr distribution error= $fpct% margin=$marginS%"
                val subtitle = "optimal rms sampling, ntrials=100"
                val scaleType = ScaleType.LogLinear
                val writeFile = "$dirName/distribution$fpct.$marginS"

                genericPlotter(
                    titleS = title,
                    subtitleS = subtitle,
                    writeFile = writeFile,
                    scaleType = scaleType,
                    data = useData,
                    xname = "percentiles", xfld = { it.xval.toDouble() },
                    yname = "nmvrs", yfld = { it.nmvrs },
                    catName = "error rate", catfld = { it.cat },
                    addPoints = true,
                )
            }
        }
    }

    @Test
    fun makeCoSimDistErrorMargin1() {
        val name = "compareCorlaAndRlauxe"
        val dirName = "$plotsDir/corla/$name"
        val io = WorkflowResultsIO("$dirName/${name}.csv")
        val data: List<WorkflowResult> = io.readResults()

        for (errorRates in listOf(.0005, .001, .0015, .002)) {
            val fpct = dfn(100.0 * errorRates, 2)

            val errorData = data.filter { work ->
                val cat = work.parameters["cat"]!! as String
                cat.contains(fpct)
            }

            val order = mutableListOf<String>()
            val useData = mutableListOf<NmvrDData>()
            errorData.forEach { work ->
                val cat = work.parameters["cat"]!! as String
                val tokns = cat.split("-")
                val marginS = dfn(100.0 * work.margin, 1)
                val newCat = "${tokns[0]} $marginS%"
                order.add(newCat)
                work.dist.sorted().forEachIndexed { idx, it -> useData.add(NmvrDData(idx, it.toDouble(), newCat)) }
            }

            val title = "Colorado2020G mvr distribution for errorRate= $fpct%"
            val subtitle = "optimal rms sampling, ntrials=100"
            val scaleType = ScaleType.LogLinear
            val writeFile = "$dirName/distribution$fpct"

            genericPlotter(
                titleS = title,
                subtitleS = subtitle,
                writeFile = writeFile,
                scaleType = scaleType,
                data = useData,
                xname = "percentiles", xfld = { it.xval.toDouble() },
                yname = "nmvrs", yfld = { it.nmvrs },
                catName = "margin %", catfld = { it.cat },
                addPoints = true,
                colorChoices = { colorChoices(it) },
                catOrdering = CatList(order)
            )
        }
    }

    @Test
    fun makeCoSimDistErrorMargin() {
        val name = "compareCorlaAndRlauxe"
        val dirName = "$plotsDir/corla/$name"
        val io = WorkflowResultsIO("$dirName/${name}.csv")
        val data: List<WorkflowResult> = io.readResults()

        for (errorRates in listOf(.0005, .001, .0015, .002)) {
            val fpct = dfn(100.0 * errorRates, 2)

            val errorData = data.filter { work ->
                val cat = work.parameters["cat"]!! as String
                cat.contains(fpct)
            }

            val dataGrouped : Map<String, List<WorkflowResult>> = errorData.groupBy { work ->
                val cat = work.parameters["cat"]!! as String
                val tokns = cat.split("-")
                val marginS = dfn(100.0 * work.margin, 1)
                "${tokns[0]} $marginS%"
            }
            var ntrials = 0
            val nmvrDData = dataGrouped.map { (name, results) ->
                val allList = results.map { it.dist }.flatten()

                ntrials = allList.size
                // println("$name: ${allList.min()} .. ${allList.max()}")
                val work = results.first() // only one
                val sum = work.errors!!.values.sum()
                println("'$name' errorRates=$errorRates errors=${work.errors} calcRate = ${dfn(sum/work.samplesUsed/ntrials, 4)}")

                val percentiles = calcPercentilesFromInt(allList).toList() // SUMS OVER MARGINS ...
                percentiles.map { NmvrDData(it.first, it.second, name) }
            }.flatten().toMutableList()

            val cats = mutableListOf<Pair<String, String>>()
            val wtf = dataGrouped.keys.toList()
            wtf.forEach {
                val tokn = it.split(" ")
                cats.add(Pair(tokn[1],tokn[0],))
            }

            val comparator = compareBy<Pair<String, String>>({ it.first }, { it.second })
            val order = cats.sortedWith(comparator).map { "${it.second} ${it.first}" }

           /* val N = 100000
            val margins = listOf(.003, .005, .01, .02)
            margins.forEach { margin ->
                // fun estimateCorla(
                //    riskLimit: Double,
                //    dilutedMargin: Double,
                //    gamma: Double = 1.03905,
                //    twoOver: Int = 0,
                //    oneOver: Int = 0,
                //    oneUnder: Int = 0,
                //    twoUnder: Int = 0,
                //)
                val marginS = dfn(100.0 * margin, 1)
                val cat = "estCo $marginS%"
                val nerr = roundToClosest(errorRates * N)

                val corlaEst = estimateCorla(.03, margin, 1.03905, nerr, nerr, nerr, nerr)
                repeat(101) { nmvrDData.add(NmvrDData(it, corlaEst.toDouble(), cat)) }
            } */


            val title = "Colorado2020G mvr distribution for errorRate= $fpct%"
            val subtitle = "optimal rms sampling, ntrials=$ntrials"
            val scaleType = ScaleType.LogLinear
            val writeFile = "$dirName/distribution$fpct"

            genericPlotter(
                titleS = title,
                subtitleS = subtitle,
                writeFile = writeFile,
                scaleType = scaleType,
                data = nmvrDData,
                xname = "percentiles", xfld = { it.xval.toDouble() },
                yname = "nmvrs", yfld = { it.nmvrs },
                catName = "margin %", catfld = { it.cat },
                addPoints = true,
                colorChoices = { distColorChoices(it) },
                catOrdering = CatList(order)
            )
            println("ok")
        }
    }

}

fun distColorChoices(cats: Set<String>): Array<Pair<String, Color>> {
    val result = mutableListOf<Pair<String, Color>>()
    cats.forEach { cat ->
        val color = when {
            cat.contains("corla") -> Color.RED
            cat.contains("estCo") -> Color.LIGHT_GREEN
            else -> Color.BLUE
        }
        result.add(Pair(cat, color))
    }
    return result.toTypedArray()
}