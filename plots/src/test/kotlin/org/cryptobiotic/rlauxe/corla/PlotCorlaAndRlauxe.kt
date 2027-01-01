package org.cryptobiotic.rlauxe.corla

import org.cryptobiotic.rlauxe.util.ConcurrentTask
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.rlaplots.*
import org.cryptobiotic.rlauxe.util.Locations.plotsDir
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.workflow.*
import org.jetbrains.kotlinx.kandy.util.color.Color
import kotlin.io.path.Path
import kotlin.test.Test

class PlotCorlaAndRlauxe {
    val nruns = 1000
    val N = 100000
    val risk = .03

    val topPlot = "$plotsDir/corla/compareCorlaAndRlauxe"
    val csvfile = "$topPlot/compareCorlaAndRlauxe.csv"
    val name = "compareCorlaAndRlauxe"

    @Test
    fun compareCorlaAndRlauxe() {

        val margins = listOf(.003, .005, .01, .02)

        val fuzzPcts = listOf(.0005, .001, .0015, .002) // listOf(.00, .001, .0025, .005, .0075, .01)

        // val clcaErrorRates: ClcaErrorRates = TausRateTable.makeErrorRates(2, .001, N, .042, 1.0)
        // val apriori = TausRates(clcaErrorRates.errorRates)
        // val clcaConfig = ClcaConfig(apriori = apriori)
        val config = Config.from(AuditType.CLCA, riskLimit = risk)

        val stopwatch = Stopwatch()
        val tasks = mutableListOf<ConcurrentTask<List<WorkflowResult>>>()
        val order = mutableListOf<String>()

        for (margin in margins) {
            fuzzPcts.forEach { fuzzPct ->
                val fpct = dfn(100.0 * fuzzPct, 2)
                val rcat = "rlaux-$fpct"

                val rlauxeTask = ClcaSingleRoundAuditTaskGenerator(
                    N, margin, 0.0, 0.0, fuzzPct,
                    parameters = mapOf("nruns" to nruns.toDouble(), "fuzzPct" to fuzzPct, "cat" to rcat),
                    config = config,
                )
                tasks.add(RepeatedWorkflowRunner(nruns, rlauxeTask))
                order.add(rcat)

                val ccat = "corla-$fpct"
                val corlaTask = CorlaSingleRoundAuditTaskGenerator(
                    N, margin, 0.0, 0.0, fuzzPct,
                    parameters = mapOf("nruns" to nruns.toDouble(), "fuzzPct" to fuzzPct, "cat" to ccat),
                    auditConfig = config,
                )
                tasks.add(RepeatedWorkflowRunner(nruns, corlaTask))
                order.add(ccat)
            }
        }

        // run tasks concurrently and average the results
        val results: List<WorkflowResult> = runRepeatedWorkflowsAndAverage(tasks)
        println("that took ${stopwatch.took()}")

        validateOutputDir(Path(topPlot))
        val writer = WorkflowResultsIO(csvfile)
        writer.writeResults(results)

        order.reverse()
        val subtitle = "Nc=${N} nruns=${nruns} riskLimit=$risk"
        showSampleSizes(name, topPlot, subtitle, ScaleType.Linear, catOrdering = CatList(order))
        showSampleSizes(name, topPlot, subtitle, ScaleType.LogLinear, catOrdering = CatList(order))
        showSampleSizes(name, topPlot, subtitle, ScaleType.LogLog, catOrdering = CatList(order))
        sampleSizesVsMarginStdDev(name = name, dirName = topPlot, subtitle = subtitle)

        println("took = $stopwatch")
        // 100 trials on joncifer took = 258.8 s
        // 100 trials on stormy took = 284.5 s
        // 1000 trials on stormy 3065 s
    }


    fun showSampleSizes(
        name: String,
        dirName: String,
        subtitle: String,
        scaleType: ScaleType,
        catOrdering: Comparator<String>? = null
    ) {
        val io = WorkflowResultsIO(csvfile)
        val data = io.readResults()
        wrsPlot(
            titleS = "Corla vs Rlauxe",
            subtitleS = subtitle,
            writeFile = "$dirName/${name}${scaleType.name}",
            wrs = data,
            xname = "margin %", xfld = { 100 * it.mvrMargin },
            yname = "avg samplesNeeded", yfld = { it.samplesUsed },
            catName = "error rate %", catfld = { category(it) },
            scaleType = scaleType,
            // colorChoices = { colorChoices(it) },
            catOrdering = catOrdering,
        )
    }

    fun sampleSizesVsMarginStdDev(
        dirName: String, name: String, subtitle: String,
    ) {
        val io = WorkflowResultsIO(csvfile)
        val data = io.readResults()

        wrsErrorBars(
            titleS = "$name samples needed",
            subtitleS = subtitle,
            wrs = data,
            xname = "margin", xfld = { it.mvrMargin },
            yname = "samplesNeeded", yfld = { it.samplesUsed },
            yupperFld = { it.samplesUsed + it.usedStddev },
            ylowerFld = { it.samplesUsed - it.usedStddev },
            // scaleType = ScaleType.LogLog, // only linear
            catName = "type.fuzz", catFld = { category(it) },
            writeFile = "$dirName/${name}Stddev",
            colorChoices = { colorChoices(it) },
        )
    }

    fun sampleSizesVsMarginScatter(
        dirName: String, name: String, subtitle: String,
    ) {
        val io = WorkflowResultsIO("$dirName/${name}.csv")
        val data = io.readResults()

        // fun wrsScatterPlot(
        //    titleS: String,
        //    subtitleS: String,
        //    wrs: List<WorkflowResult>,
        //    writeFile: String, // no suffix
        //    xname: String, yname: String, runName: String,
        //    xfld: (WorkflowResult) -> Double,
        //    yfld: (WorkflowResult) -> Double,
        //    runFld: (WorkflowResult) -> String,
        //    scaleType: ScaleType = ScaleType.Linear,
        //    colorChoices: ((Set<String>) -> Array<Pair<String, Color>>)? = null
        //)
        wrsScatterPlot(
            titleS = "$name samples needed",
            subtitleS = subtitle,
            wrs = data,
            xname = "margin", xfld = { it.mvrMargin },
            yname = "samplesNeeded", yfld = { it.samplesUsed },
            // scaleType = ScaleType.LogLog, // only linear
            runName = "type.fuzz", runFld = { category(it) },
            colorChoices = { colorChoices(it) },
            writeFile = "$dirName/${name}Scatter",
        )
    }
}

fun colorChoices(cats: Set<String>): Array<Pair<String, Color>> {
    val result = mutableListOf<Pair<String, Color>>()
    cats.forEach { cat ->
        val color = if (cat.contains("corla")) Color.RED else Color.BLUE
        result.add( Pair(cat, color))
    }
    return result.toTypedArray()
}

/*

    @Test
    fun genAuditWithPhantomsPlots() {
        val name = "compareCorlaAndRlauxeWithPhantoms"
        val dirName = "$home/rla/plots/corla/$name"

        val fuzzPct = 0.0
        val margin = .02
        val config = Config.from(AuditType.CLCA, riskLimit = risk)

        val phantoms = listOf(.00, .001, .002, .005, .01, .02)
        val stopwatch = Stopwatch()

        val tasks = mutableListOf<ConcurrentTask<List<WorkflowResult>>>()

        phantoms.forEach { phantomPct ->
            val corlaTask = CorlaSingleRoundAuditTaskGenerator(
                N, margin, 0.0, phantomPct, mvrsFuzzPct=fuzzPct,
                parameters = mapOf("nruns" to nruns, "phantom" to phantomPct, "cat" to "corla"),
                auditConfig = config,
            )
            tasks.add(RepeatedWorkflowRunner(nruns, corlaTask))

            val rlauxeTask = ClcaSingleRoundAuditTaskGenerator(
                N, margin, 0.0, phantomPct, mvrsFuzzPct=fuzzPct,
                parameters=mapOf("nruns" to nruns.toDouble(), "phantom" to phantomPct, "cat" to "clca"),
                config = config,
            )
            tasks.add(RepeatedWorkflowRunner(nruns, rlauxeTask))
        }

        // run tasks concurrently and average the results
        val results: List<WorkflowResult> = runRepeatedWorkflowsAndAverage(tasks)
        println(stopwatch.took())

        validateOutputDir(Path(dirName))
        val writer = WorkflowResultsIO("$dirName/${name}.csv")
        writer.writeResults(results)

        val subtitle = "margin=${df(margin)} Nc=${N} nruns=${nruns} mvrFuzz=${fuzzPct}"
        // showSampleSizesVsPhantomPct in AuditsWithPhantoms
        showSampleSizesVsPhantomPct(dirName, name, subtitle, ScaleType.Linear, catName="auditType") // , CatOrdering())
        showSampleSizesVsPhantomPct(dirName, name, subtitle, ScaleType.LogLinear, catName="auditType")
        showSampleSizesVsPhantomPct(dirName, name, subtitle, ScaleType.LogLog, catName="auditType")
    }
 */