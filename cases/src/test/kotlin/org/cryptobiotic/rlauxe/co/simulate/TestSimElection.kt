package org.cryptobiotic.rlauxe.co.simulate

import org.cryptobiotic.rlauxe.co.simulate.SimElection
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Locations.plotsDir
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.Welford
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import kotlin.test.Test


class TestSimElection {
    val nthreads = 30

    @Test
    fun testSimElection() {
        val stopwatch = Stopwatch()
        val ntrials = 10

        val fileout1 = "$plotsDir/corla/sim2020/nmvrs.$ntrials.csv"
        val writer1: OutputStreamWriter = FileOutputStream(fileout1).writer()
        writer1.write("error, trial, round1, round2, round3, round4, ... \n")

        val fileout2 = "$plotsDir/corla/sim2020/risk.$ntrials.csv"
        val writer2: OutputStreamWriter = FileOutputStream(fileout2).writer()
        writer2.write("error, trial, rmsRisk, contest1, contest2, contest3, contest4, contest5, ... \n")

        var first = true
        var firstIds = emptyList<Int>()
        for (error in listOf(0.0, .00025, .0005, .001, .002, .003, .004, .005)) {
            println("\nerror=$error")
            val sim = SimElection("$cases/corla/2020", error)
            val results = sim.run(ntrials, nthreads) // concurrrent
            // results.forEach { println(it) }

            results.forEach { result ->
                writer1.write("$error, ${result.trial}")
                result.roundMvrs.forEach { writer1.write(", ${it}")}
                writer1.write("\n")

                val contestIds = result.riskUntargeted.keys.sorted()
                if (first) {
                    first = false
                    firstIds = contestIds
                    writer2.write(",,")
                    contestIds.forEach { writer2.write(", ${it}")}
                    writer2.write("\n")
                }

                if (contestIds != firstIds) throw RuntimeException("wrong contest ids")
                writer2.write("$error, ${result.trial}")
                result.riskUntargeted.values.forEach { writer2.write(", ${it}")}
                writer2.write("\n")
            }

            var round = 0
            while (true) {
                val welford = Welford()
                results.filter { it.roundMvrs.size > round }.forEach { welford.update(it.roundMvrs[round].toDouble()) }
                if (welford.count == 0) break
                println("nmvrs in round ${round + 1}: ${welford.show()}")
                round++
            }
            val welford2 = Welford()
            results.forEach { welford2.update(it.rmsRisk) }
            println("         rmsRisk: ${welford2.show()}")
            println("untargeted contests= ${firstIds.size}")

            // TODO write the contest risks to separate file
        }
        writer1.close()
        writer2.close()

        println("everything took $stopwatch")
    }
}

// error     = 0 count=10, mean=6158.1000 stddev=21.0259
// error = .0011 count=10, mean=6569.1000 stddev=445.9954
// error = .0022 count=10, mean=7148.2000 stddev=800.1417
// error = .0044 count=10, mean=9475.6000 stddev=1624.4527

// errorRate = 0.0
//took 874.4 s for 100 trials

/*
took 892.6 s for 100 trials
AuditResult(nmvrs=7095, roundMvrs=[6153, 942], rmsRisk=0.26350657946726885)
AuditResult(nmvrs=6632, roundMvrs=[6147, 485], rmsRisk=0.2632017629662984)
AuditResult(nmvrs=6256, roundMvrs=[6172, 84], rmsRisk=0.2704781111090051)
AuditResult(nmvrs=7465, roundMvrs=[6172, 1293], rmsRisk=0.26736419811344425)
AuditResult(nmvrs=6156, roundMvrs=[6156], rmsRisk=0.2814825644750364)
AuditResult(nmvrs=6182, roundMvrs=[6153, 29], rmsRisk=0.27416350862110933)
AuditResult(nmvrs=6247, roundMvrs=[6187, 60], rmsRisk=0.27029470975380443)
AuditResult(nmvrs=6339, roundMvrs=[6185, 154], rmsRisk=0.2595603746888779)
AuditResult(nmvrs=6750, roundMvrs=[6188, 562], rmsRisk=0.26255123479692655)
AuditResult(nmvrs=6190, roundMvrs=[6190], rmsRisk=0.26621110117754976)
AuditResult(nmvrs=6659, roundMvrs=[6157, 502], rmsRisk=0.26857897618483356)
AuditResult(nmvrs=7176, roundMvrs=[6155, 1021], rmsRisk=0.2648458382071976)
AuditResult(nmvrs=6583, roundMvrs=[6138, 445], rmsRisk=0.27264153972147576)
AuditResult(nmvrs=6203, roundMvrs=[6203], rmsRisk=0.2561904064931066)
AuditResult(nmvrs=7498, roundMvrs=[6176, 1322], rmsRisk=0.25908671749111295)
AuditResult(nmvrs=6355, roundMvrs=[6180, 175], rmsRisk=0.26694160877078044)
AuditResult(nmvrs=6347, roundMvrs=[6125, 222], rmsRisk=0.27437161980943087)
AuditResult(nmvrs=7232, roundMvrs=[6168, 1064], rmsRisk=0.2704192518393544)
AuditResult(nmvrs=6678, roundMvrs=[6205, 473], rmsRisk=0.2660194242663622)
AuditResult(nmvrs=6200, roundMvrs=[6200], rmsRisk=0.25915854086840145)
AuditResult(nmvrs=7824, roundMvrs=[6169, 1655], rmsRisk=0.25773327606932267)
AuditResult(nmvrs=6576, roundMvrs=[6138, 438], rmsRisk=0.2611367784650171)
AuditResult(nmvrs=6596, roundMvrs=[6131, 465], rmsRisk=0.26221852920639693)
AuditResult(nmvrs=8017, roundMvrs=[6166, 715, 1136], rmsRisk=0.25972380266927203)
AuditResult(nmvrs=7505, roundMvrs=[6147, 906, 452], rmsRisk=0.26490066511230814)
AuditResult(nmvrs=6802, roundMvrs=[6171, 631], rmsRisk=0.30025255702785264)
AuditResult(nmvrs=6543, roundMvrs=[6181, 362], rmsRisk=0.2772803760268921)
AuditResult(nmvrs=6573, roundMvrs=[6096, 477], rmsRisk=0.2526566815479257)
AuditResult(nmvrs=8384, roundMvrs=[6151, 1821, 412], rmsRisk=0.25989044201801476)
AuditResult(nmvrs=6352, roundMvrs=[6175, 177], rmsRisk=0.258806477182228)
AuditResult(nmvrs=7754, roundMvrs=[6159, 1595], rmsRisk=0.25872283815387065)
AuditResult(nmvrs=6832, roundMvrs=[6171, 661], rmsRisk=0.26660241698653875)
AuditResult(nmvrs=7655, roundMvrs=[6123, 1532], rmsRisk=0.27311983189635197)
AuditResult(nmvrs=6139, roundMvrs=[6139], rmsRisk=0.26812781912388195)
AuditResult(nmvrs=6954, roundMvrs=[6134, 820], rmsRisk=0.2675143630353842)
AuditResult(nmvrs=6455, roundMvrs=[6170, 285], rmsRisk=0.2673394363177643)
AuditResult(nmvrs=6305, roundMvrs=[6145, 160], rmsRisk=0.2699720273925597)
AuditResult(nmvrs=8257, roundMvrs=[6161, 893, 1203], rmsRisk=0.2642649689965915)
AuditResult(nmvrs=6131, roundMvrs=[6131], rmsRisk=0.26457154229902086)
AuditResult(nmvrs=7026, roundMvrs=[6117, 909], rmsRisk=0.26152629867080135)
AuditResult(nmvrs=7311, roundMvrs=[6220, 1091], rmsRisk=0.27681759537091727)
AuditResult(nmvrs=6253, roundMvrs=[6192, 61], rmsRisk=0.2679409718827439)
AuditResult(nmvrs=6756, roundMvrs=[6107, 649], rmsRisk=0.25717055927838056)
AuditResult(nmvrs=7446, roundMvrs=[6175, 1271], rmsRisk=0.2629520046249638)
AuditResult(nmvrs=6697, roundMvrs=[6187, 510], rmsRisk=0.25422945156886007)
AuditResult(nmvrs=6733, roundMvrs=[6141, 592], rmsRisk=0.2650967179030317)
AuditResult(nmvrs=7134, roundMvrs=[6129, 1005], rmsRisk=0.2824167158336211)
AuditResult(nmvrs=6381, roundMvrs=[6132, 249], rmsRisk=0.25877889100839124)
AuditResult(nmvrs=7283, roundMvrs=[6198, 1085], rmsRisk=0.26327705672620505)
AuditResult(nmvrs=7993, roundMvrs=[6172, 714, 1107], rmsRisk=0.2680780232941924)
AuditResult(nmvrs=6607, roundMvrs=[6187, 420], rmsRisk=0.2627269185010875)
AuditResult(nmvrs=7830, roundMvrs=[6140, 1690], rmsRisk=0.27960945849625307)
AuditResult(nmvrs=6571, roundMvrs=[6183, 388], rmsRisk=0.25452424212038577)
AuditResult(nmvrs=6433, roundMvrs=[6118, 315], rmsRisk=0.2562385535953308)
AuditResult(nmvrs=6913, roundMvrs=[6213, 700], rmsRisk=0.2661847763947293)
AuditResult(nmvrs=6212, roundMvrs=[6150, 62], rmsRisk=0.26018109950284424)
AuditResult(nmvrs=6243, roundMvrs=[6153, 90], rmsRisk=0.2660148589730842)
AuditResult(nmvrs=6442, roundMvrs=[6131, 311], rmsRisk=0.2742711358738935)
AuditResult(nmvrs=7053, roundMvrs=[6163, 890], rmsRisk=0.2824875782920034)
AuditResult(nmvrs=6147, roundMvrs=[6138, 9], rmsRisk=0.264586054239812)
AuditResult(nmvrs=6297, roundMvrs=[6174, 123], rmsRisk=0.2620411942532846)
AuditResult(nmvrs=6165, roundMvrs=[6165], rmsRisk=0.2552493208217976)
AuditResult(nmvrs=6769, roundMvrs=[6137, 632], rmsRisk=0.2681193314475887)
AuditResult(nmvrs=7224, roundMvrs=[6161, 1063], rmsRisk=0.2703393551143417)
AuditResult(nmvrs=6572, roundMvrs=[6186, 386], rmsRisk=0.2638384203563121)
AuditResult(nmvrs=6531, roundMvrs=[6145, 386], rmsRisk=0.2671141094201654)
AuditResult(nmvrs=6409, roundMvrs=[6195, 214], rmsRisk=0.26410850390851165)
AuditResult(nmvrs=6832, roundMvrs=[6167, 665], rmsRisk=0.2612895407751302)
AuditResult(nmvrs=7251, roundMvrs=[6137, 1114], rmsRisk=0.2628817771749863)
AuditResult(nmvrs=8776, roundMvrs=[6071, 2705], rmsRisk=0.2636526725913328)
AuditResult(nmvrs=6176, roundMvrs=[6176], rmsRisk=0.2565179136030768)
AuditResult(nmvrs=8286, roundMvrs=[6121, 2165], rmsRisk=0.26170951625101124)
AuditResult(nmvrs=6933, roundMvrs=[6159, 774], rmsRisk=0.2685368226049507)
AuditResult(nmvrs=6696, roundMvrs=[6137, 559], rmsRisk=0.25821752716996865)
AuditResult(nmvrs=6604, roundMvrs=[6189, 415], rmsRisk=0.2690044775934624)
AuditResult(nmvrs=6277, roundMvrs=[6166, 111], rmsRisk=0.2597579818249245)
AuditResult(nmvrs=6943, roundMvrs=[6198, 745], rmsRisk=0.2548955601956467)
AuditResult(nmvrs=7258, roundMvrs=[6147, 673, 438], rmsRisk=0.2638496844471596)
AuditResult(nmvrs=6825, roundMvrs=[6152, 673], rmsRisk=0.27067683889765337)
AuditResult(nmvrs=7280, roundMvrs=[6182, 1098], rmsRisk=0.2543034862175203)
AuditResult(nmvrs=6154, roundMvrs=[6154], rmsRisk=0.26762538393414087)
AuditResult(nmvrs=6818, roundMvrs=[6182, 636], rmsRisk=0.27179314491351975)
AuditResult(nmvrs=7128, roundMvrs=[6196, 461, 471], rmsRisk=0.26769719560557104)
AuditResult(nmvrs=6214, roundMvrs=[6214], rmsRisk=0.2544435820377114)
AuditResult(nmvrs=6240, roundMvrs=[6150, 90], rmsRisk=0.25711444834753494)
AuditResult(nmvrs=6887, roundMvrs=[6183, 704], rmsRisk=0.2603720857695717)
AuditResult(nmvrs=6886, roundMvrs=[6206, 680], rmsRisk=0.271116202975343)
AuditResult(nmvrs=7661, roundMvrs=[6139, 1522], rmsRisk=0.26402292429211605)
AuditResult(nmvrs=6475, roundMvrs=[6115, 360], rmsRisk=0.2733847446592453)
AuditResult(nmvrs=6816, roundMvrs=[6185, 631], rmsRisk=0.26985299102673166)
AuditResult(nmvrs=6276, roundMvrs=[6209, 67], rmsRisk=0.2612734902085573)
AuditResult(nmvrs=7228, roundMvrs=[6176, 1052], rmsRisk=0.2745749296863194)
AuditResult(nmvrs=6965, roundMvrs=[6181, 784], rmsRisk=0.2753542232826172)
AuditResult(nmvrs=6326, roundMvrs=[6189, 137], rmsRisk=0.27390254165564276)
AuditResult(nmvrs=6163, roundMvrs=[6163], rmsRisk=0.26090274602960695)
AuditResult(nmvrs=6956, roundMvrs=[6184, 772], rmsRisk=0.2545997968036681)
AuditResult(nmvrs=6970, roundMvrs=[6191, 735, 44], rmsRisk=0.26184714667114645)
AuditResult(nmvrs=6210, roundMvrs=[6182, 28], rmsRisk=0.255603199696779)
AuditResult(nmvrs=6330, roundMvrs=[6198, 132], rmsRisk=0.2621445142056424)
AuditResult(nmvrs=7025, roundMvrs=[6169, 856], rmsRisk=0.2544401984529702)

error=0.0011 nmvrs: count=100, mean=6811.9300 stddev=579.1867
        rmsRisk: count=100, mean=0.2653 stddev=0.0076
 */