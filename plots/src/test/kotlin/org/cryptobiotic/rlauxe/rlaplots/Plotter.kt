package org.cryptobiotic.rlauxe.rlaplots

import org.jetbrains.kotlinx.dataframe.api.cast
import org.jetbrains.kotlinx.dataframe.api.dataFrameOf
import org.jetbrains.kotlinx.kandy.dsl.plot
import org.jetbrains.kotlinx.kandy.letsplot.export.save
import org.jetbrains.kotlinx.kandy.letsplot.feature.layout
import org.jetbrains.kotlinx.kandy.util.color.Color
import org.jetbrains.kotlinx.kandy.util.context.invoke
import org.jetbrains.kotlinx.statistics.binning.BinsAlign
import org.jetbrains.kotlinx.statistics.binning.BinsOption
import org.jetbrains.kotlinx.statistics.kandy.layers.histogram
import org.jetbrains.kotlinx.statistics.plotting.bin.statBin
import org.jetbrains.kotlinx.statistics.stats.mean

// not generic
fun plotHistogram(
    titleS: String,
    subtitleS: String,
    writeFile: String,
    xname: String,
    yname: String,
    xvalues: List<Int>,
    binWidth: Double = 2.0,
    binAlign: Double? = 0.0
) {
    val weight = 100.0 / xvalues.size
    val weights = xvalues.map { weight }
    val mean = xvalues.mean()

    val df = dataFrameOf(xname to xvalues, yname to weights)
    // df.statBin(xname, yname, binsOption = BinsOption.byWidth(2.0), binsAlign = BinsAlign.boundary(mean))

    val plot = df.plot {
        histogram(xname,
            binsOption = BinsOption.byWidth(binWidth),
            binsAlign = BinsAlign.boundary(binAlign ?: mean)
        ) {
            y(Stat.countWeighted)
            y.axis.name = yname
            fillColor = org.jetbrains.kotlinx.kandy.util.color.Color.RED
            width = 0.8
            borderLine {
                color = org.jetbrains.kotlinx.kandy.util.color.Color.BLACK
                width = 0.5
            }
        }
        layout {
            title = titleS
            subtitle = subtitleS
        }
    }

    plot.save("${writeFile}.png")
    plot.save("${writeFile}.html")
    println("saved to $writeFile")
}

fun plotDoubleHistogram(
    titleS: String,
    subtitleS: String,
    writeFile: String,
    xname: String,
    yname: String,
    xvalues: List<Double>,
    binWidth: Double = 2.0,
    binAlign: Double? = 0.0
) {
    val weight = 100.0 / xvalues.size
    val weights = xvalues.map { weight }
    val mean = xvalues.mean()

    val df = dataFrameOf(xname to xvalues, yname to weights)
    val doubleCol = df[xname].cast<Double>()

    //df.statBin(xname, yname, binsOption = BinsOption.byWidth(binWidth),
    //    binsAlign = BinsAlign.boundary(binAlign ?: mean))

    val plot = df.plot {
        histogram(
            xname,
            binsOption = BinsOption.byWidth(binWidth),
            binsAlign = BinsAlign.boundary(binAlign ?: mean)
        ) {
            y(Stat.countWeighted)
            y.axis.name = yname
            x(doubleCol)
            fillColor = org.jetbrains.kotlinx.kandy.util.color.Color.RED
            width = 0.8
            borderLine {
                color = org.jetbrains.kotlinx.kandy.util.color.Color.BLACK
                width = 0.5
            }
        }
        layout {
            title = titleS
            subtitle = subtitleS
        }
    }

    plot.save("${writeFile}.png")
    plot.save("${writeFile}.html")
    println("saved to $writeFile")
}

fun plotDoubleHistogram2(
    titleS: String,
    subtitleS: String,
    writeFile: String,
    xname: String,
    yname: String,
    xvalues: List<Double>,
    binWidth: Double = 2.0,
    binAlign: Double = 0.0
) {
    val simpleHistogram = plot {
        histogram(
            x = xvalues,
            binsOption = BinsOption.byWidth(binWidth),      // Fixed bin width as a Double
            binsAlign = BinsAlign.boundary(binAlign)       // Align bin edges to 50.0
        ) {
            fillColor = Color.hex("#3B82F6")
            alpha = 0.85
            borderLine {
                color = Color.WHITE
                width = 1.0
            }
            x.axis.name = xname
            y.axis.name = yname
        }

        layout {
            title = titleS
            subtitle = subtitleS
        }
    }

    // Export to image (saves to build/plots/ or project root depending on path)
    simpleHistogram.save("${writeFile}.png")
    simpleHistogram.save("${writeFile}.html")
    println("saved to $writeFile")
}
