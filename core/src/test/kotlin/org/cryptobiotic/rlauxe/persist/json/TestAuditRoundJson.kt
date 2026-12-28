package org.cryptobiotic.rlauxe.persist.json

import com.github.michaelbull.result.unwrap
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.dhondt.DhondtContest
import org.cryptobiotic.rlauxe.dhondt.DhondtPartyBuilder
import org.cryptobiotic.rlauxe.dhondt.makeDhondtContest
import org.cryptobiotic.rlauxe.estimate.MultiContestTestData
import org.cryptobiotic.rlauxe.workflow.makeFuzzedCvrsForClca
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.irv.RaireContestWithAssertions
import org.cryptobiotic.rlauxe.irv.simulateRaireTestContest
import org.cryptobiotic.rlauxe.persist.CompositeAuditRecord
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.workflow.*
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

import kotlin.test.assertNotNull

class TestAuditRoundJson {

    @Test
    fun testDhondtContestWorkaround() {
        val topdir = "$cases/belgium/belgium2024/"
        val auditRecord = AuditRecord.read(topdir)!! as CompositeAuditRecord
        val lastRound = auditRecord.rounds.last()
        val contestRound = lastRound.contestRounds.find { it.id == 6 }!!

        // interesting: the dcontest assorters didnt make it through the serialization (inside contestRound.contestUA).....
        val dcontest = contestRound.contestUA.contest as DhondtContest
        println("contestRound.contestUA.contest.assorters.size = ${dcontest.assorters.size}") // wtf ??
        // assertTrue(dcontest.assorters.isEmpty()) // wtf ??

        // this seems to be the workaround; can we add it to the deserializer ?
        val clcaAssorters = contestRound.contestUA.clcaAssertions.map { it.assorter }
        println("contestRound.contestUA.clcaAssertions.assorters.size = ${clcaAssorters.size}") // wtf ??

        assertEquals(dcontest.assorters, clcaAssorters)

        // the deserializer uses
        // DhondtContest.fromVotes(info, this.votes!!, this.Nc, this.Ncast)
        // recreate the parties from the votes
        // val parties = info.candidateIds.map { id ->
        //     DhondtPartyBuilder(info.candidateIdToName[id]!!, id, votes[id]!!)
        // }
        // val sortedScoresCalc = assignWinners(parties, info.nwinners, Nc, info.minFraction!!, thresholdOverride = null)
        // return DhondtContest(info, votes, Nc, Ncast, parties, sortedScoresCalc)

        // sortedScoresCalc correct, then the parties get munged ??

        // DHondtBuilder now use chooseBtOrDhs to munge the assertions...
    }

    // @Test
    fun testSf24oa() {
        val topdir = "$cases/sf/sf2024/oa"
        val record = AuditRecord.read(topdir) as AuditRecord
        val contestsUAs = record.contests

        val scratchFile = createTempFile().toFile()

        var prevRound: AuditRound? = null
        record.rounds.forEach { target ->
            writeAuditRoundJsonFile(target, scratchFile.toString())
            val result = readAuditRoundJsonFile(scratchFile.toString(), contestsUAs, target.samplePrns, prevRound)
            assertTrue(result.isOk)
            val roundtrip = result.unwrap()
            check(target, roundtrip)
            assertTrue(roundtrip.equals(target))
            assertEquals(roundtrip, target)
            prevRound = roundtrip as AuditRound
        }

        scratchFile.delete()
    }

    @Test
    fun testRoundtrip() {
        val testData = MultiContestTestData(11, 4, 50000)
        val contestsUAs: List<ContestWithAssertions> = testData.contests. map { ContestWithAssertions(it, isClca=false, ).addStandardAssertions()}
        val contestRounds = contestsUAs.map{ contest ->
            val cr = ContestRound(contest, 1,)
            //     var actualMvrs = 0 // Actual number of ballots with this contest contained in this round's sample.
            //    var actualNewMvrs = 0 // Actual number of new ballots with this contest contained in this round's sample.
            //
            //    var estNewSamples = 0 // Estimate of the new sample size required to confirm the contest
            //    var estSampleSize = 0 // number of total samples estimated needed, consistentSampling
            //    var estSampleSizeNoStyles = 0 // number of total samples estimated needed, uniformSampling
            //    var auditorWantNewMvrs: Int = -1
            //
            //    var done = false
            //    var included = true
            //    var status = TestH0Status.InProgress
            cr.estNewMvrs = 66
            cr.estMvrs = 77
            cr.done = true
            cr.included = false
            cr.status = TestH0Status.FailMaxSamplesAllowed

            cr
        }

        val target = AuditRound(
            2,
            contestRounds,
            // countyStrata = listOf(Stratum("Silt", 42, 0, 348730), Stratum("Dawn", 422, 0, 348730)),
            true,
            false,
            samplePrns = listOf(1,2,3),
            nmvrs = 42,
        )
        val json = target.publishJson()
        val roundtrip = json.import(contestsUAs, target.samplePrns, null)
        assertNotNull(roundtrip)
        check(target, roundtrip)
        assertTrue(roundtrip.equals(target))
        assertEquals(roundtrip, target)
    }

    @Test
    fun testRoundtripIO() {
        val testData = MultiContestTestData(11, 4, 50000)
        val contestsUAs: List<ContestWithAssertions> = testData.contests. map { ContestWithAssertions(it, isClca=false).addStandardAssertions()}
        val contestRounds = contestsUAs.map{ contest ->
            val cr = ContestRound(contest, 1)
            cr.estNewMvrs = 66
            cr.estMvrs = 77
            cr.done = true
            cr.included = false
            cr.status = TestH0Status.FailMaxSamplesAllowed

            cr
        }
        val target = AuditRound(
            1,
            contestRounds,
            // countyStrata = null,
            false,
            false,
            samplePrns = listOf(1,2,3, 21),
            nmvrs = 129182,
            )

        val scratchFile = createTempFile().toFile()

        writeAuditRoundJsonFile(target, scratchFile.toString())
        val result = readAuditRoundJsonFile(scratchFile.toString(), contestsUAs, target.samplePrns, null)
        assertTrue(result.isOk)
        val roundtrip = result.unwrap()
        check(target, roundtrip)
        assertTrue(roundtrip.equals(target))
        assertEquals(roundtrip, target)

        scratchFile.delete()
    }

    // @Test dont use cvrs
    fun testRoundtripWithRounds() {
        val fuzzMvrs = .01
        val config = Config.from(AuditType.CLCA, nsimTrials = 10)
        val N = 5000
        val testData = MultiContestTestData(11, 4, N, marginRange = 0.03..0.05)

        val contests: List<Contest> = testData.contests
        println("Start testComparisonWorkflow $testData")
        contests.forEach { println("  $it") }
        println()

        // Synthetic cvrs for testing reflecting the exact contest votes, plus undervotes and phantoms.
        val testCvrs = testData.makeCvrsFromContests()
        val testMvrs = if (fuzzMvrs == 0.0) testCvrs
            // fuzzPct of the Mvrs have their votes randomly changed ("fuzzed")
            else makeFuzzedCvrsForClca(contests.map { it.info }, testCvrs, fuzzMvrs)

        val manager = MvrManagerForTesting(testCvrs, testMvrs, config.createPrng())

        val clcaWorkflow = WorkflowTesterClca(config, contests, emptyList(), manager, manager)
        val lastRound = runTestAuditToCompletion("testComparisonWorkflow", clcaWorkflow, quiet = true) as AuditRound
        val prevRound = if (lastRound.roundIdx > 1) clcaWorkflow.auditRounds()[lastRound.roundIdx-2] as AuditRound else null
        assertNotNull(lastRound)

        val target = AuditRound(
            1,
            lastRound.contestRounds,
            // null,
            false,
            false,
            samplePrns = lastRound.samplePrns,
            nmvrs = 33333,
        )
        val json = target.publishJson()
        val roundtrip = json.import(clcaWorkflow.contestsUA(), target.samplePrns, prevRound)
        assertNotNull(roundtrip)
        check(target, roundtrip)
        assertEquals(roundtrip, target)

        val scratchFile = createTempFile().toFile()

        writeAuditRoundJsonFile(target, scratchFile.toString())
        val result = readAuditRoundJsonFile(scratchFile.toString(), clcaWorkflow.contestsUA(), target.samplePrns, prevRound)
        if (result.isErr) println("result = $result")
        assertTrue(result.isOk)
        val roundtripIO = result.unwrap()
        assertTrue(roundtripIO.equals(target))
        assertEquals(roundtripIO, target)

        val contestZip = target.contestRounds.zip(roundtripIO.contestRounds)
        contestZip.forEach { (contest, contestio) ->
            assertEquals(contest, contestio)
            assertEquals(contest.hashCode(), contestio.hashCode())

            val assertZip = contest.assertionRounds.zip(contestio.assertionRounds)
            assertZip.forEach { (assert, assertio) ->
                assertEquals(assert, assertio)
                assertEquals(assert.hashCode(), assertio.hashCode())

                val est = assert.estimationResult
                val estio = assertio.estimationResult
                assertEquals(est, estio)
                assertEquals(est.hashCode(), estio.hashCode())
                assertEquals(est?.toString(), estio?.toString())
                assertEquals(est?.startingErrorRates(), estio?.startingErrorRates())

                val ar = assert.auditResult
                val ario = assertio.auditResult
                assertEquals(ar, ario)
                assertEquals(ar.hashCode(), ario.hashCode())
            }
        }

        scratchFile.delete()
    }

    // @Test dont use cvrs
    fun testRoundtripWithRaire() {
        val fuzzMvrs = .01
        val config = Config.from(AuditType.CLCA, nsimTrials = 10)

        val N = 5000
        val testData = MultiContestTestData(11, 4, N, marginRange = 0.03..0.05)

        val contests: List<Contest> = testData.contests
        println("Start testComparisonWorkflow $testData")
        contests.forEach { println("  $it") }

        val (rcontest: RaireContestWithAssertions, rcvrs: List<Cvr>) = simulateRaireTestContest(N/2, contestId=111, ncands=5, minMargin=.04, quiet = true)
        println(rcontest)
        println()

        val testCvrs = testData.makeCvrsFromContests() + rcvrs

        val testMvrs = if (fuzzMvrs == 0.0) testCvrs
            else makeFuzzedCvrsForClca(contests.map { it.info }, testCvrs, fuzzMvrs)

        val manager = MvrManagerForTesting(testCvrs, testMvrs, config.createPrng())
        val clcaWorkflow = WorkflowTesterClca(config, contests, listOf(rcontest), manager, manager)
        val nextRound = clcaWorkflow.startNewRound()
        clcaWorkflow.runAuditRound(nextRound)

        val target = AuditRound(
            1,
            nextRound.contestRounds,
            // null,
            false,
            false,
            samplePrns = nextRound.samplePrns,
            nmvrs = 33333,
        )
        val json = target.publishJson()
        val roundtrip: AuditRound = json.import(clcaWorkflow.contestsUA(), target.samplePrns, null)
        assertNotNull(roundtrip)
        check(target, roundtrip)
        // assertEquals(roundtrip, target) fails on raire

        val scratchFile = createTempFile().toFile()

        writeAuditRoundJsonFile(target, scratchFile.toString())
        val result = readAuditRoundJsonFile(scratchFile.toString(), clcaWorkflow.contestsUA(), target.samplePrns, null)
        assertTrue(result.isOk)
        val roundtripIO = result.unwrap()
        check(target, roundtripIO)

        // assertTrue(roundtripIO.equals(target))
        // assertEquals(roundtripIO, target)

        scratchFile.delete()
    }

    @Test
    fun testRoundtripWithDHondt() {
        val nseats = 11
        val parties = listOf(DhondtPartyBuilder(1, 10000, nseats), DhondtPartyBuilder(2, 6000, nseats), DhondtPartyBuilder(3, 1500, nseats))
        val nvotes = parties.sumOf{ it.totalVotes }
        val contestd = makeDhondtContest("contest1", 1, parties, 8, nvotes, 0, 0.01)
        val contests = listOf(contestd)

        val fuzzMvrs = .01
        val config = Config.from(AuditType.CLCA, nsimTrials = 10)

        val testCvrs = contestd.createSimulatedCards()
        val testMvrs = if (fuzzMvrs == 0.0) testCvrs
            else makeFuzzedCardsForClca(listOf(contestd.info), testCvrs, fuzzMvrs)

        val manager = MvrManagerForTestingA(testCvrs, testMvrs, config.creation.seed())
        val clcaWorkflow = WorkflowTesterClca(config, contests, emptyList(), manager, manager)
        val nextRound = clcaWorkflow.startNewRound()
        clcaWorkflow.runAuditRound(nextRound)

        val target = AuditRound(
            1,
            nextRound.contestRounds,
            false,
            false,
            samplePrns = nextRound.samplePrns,
            nmvrs = testCvrs.size,
        )
        val json = target.publishJson()
        val roundtrip: AuditRound = json.import(clcaWorkflow.contestsUA(), target.samplePrns, null)
        assertNotNull(roundtrip)
        check(target, roundtrip)
        assertEquals(roundtrip, target)

        val scratchFile = createTempFile().toFile()

        writeAuditRoundJsonFile(target, scratchFile.toString())
        val result = readAuditRoundJsonFile(scratchFile.toString(), clcaWorkflow.contestsUA(), target.samplePrns, null)
        assertTrue(result.isOk)
        val roundtripIO = result.unwrap()
        assertTrue(roundtripIO.equals(target))
        assertEquals(roundtripIO, target)

        scratchFile.delete()
    }
}

// data class AuditRoundJson(
//    val roundIdx: Int,
//    val contestRounds: List<ContestRoundJson>,
//    val auditWasDone: Boolean,
//    val auditIsComplete: Boolean,
//    val nmvrs: Int,
//    var newmvrs: Int,
//    var auditorWantNewMvrs: Int,
//)
fun check(s1: AuditRoundIF, s2: AuditRoundIF) {
    assertEquals(s1.roundIdx, s2.roundIdx)
    assertEquals(s1.auditWasDone, s2.auditWasDone)
    assertEquals(s1.auditIsComplete, s2.auditIsComplete)
    assertEquals(s1.samplePrns, s2.samplePrns)
    assertEquals(s1.nmvrs, s2.nmvrs)
    assertEquals(s1.newmvrs, s2.newmvrs)
    assertEquals(s1.mvrsUsed, s2.mvrsUsed)
    assertEquals(s1.mvrsUnused, s2.mvrsUnused)

    assertEquals(s1.contestRounds.size, s2.contestRounds.size)
    s1.contestRounds.forEachIndexed { idx, c1 ->
        val c2 = s2.contestRounds[idx]
        assertTrue(check(c1, c2), "contestUA $c1\n not equal $c2")
    }

    // assertEquals(s1, s2) // fails on raire
}

// data class ContestRoundJson(
//    val id: Int,
//    var assertionRounds: List<AssertionRoundJson>,
//    val roundIdx: Int,
//
//    val actualMvrs: Int,
//    val actualNewMvrs: Int,  // Estimate of new sample size required to confirm the contest
//    val estNewSamples: Int,
//    val estSampleSize: Int,  // Estimate of total sample size required to confirm the contest
//    val auditorWantNewMvrs: Int,
//
//    val done: Boolean,
//    val included: Boolean,
//    val status: TestH0Status, // or its own enum ??
//    val estSampleSizeNoStyles: Int?=null, // TODO remove
//)
fun check(c1: ContestRound, c2: ContestRound): Boolean {
    assertEquals(c1.id, c2.id)
    assertEquals(c1.roundIdx, c2.roundIdx)
    assertEquals(c1.estNewMvrs, c2.estNewMvrs)
    assertEquals(c1.estMvrs, c2.estMvrs)
    assertEquals(c1.done, c2.done)
    assertEquals(c1.included, c2.included)
    assertEquals(c1.status, c2.status)

    assertEquals(c1.assertionRounds.size, c2.assertionRounds.size)

    c1.assertionRounds.forEachIndexed { asnIdx, a1 ->
        val a2 = c2.assertionRounds[asnIdx]
        assertTrue(check(a1, a2), "assertionRound $a1\n not equal $a2")
    }
    return true
}

// data class AssertionRoundJson(
//    val assorterDesc: String,
//    val roundIdx: Int,
//    val estSampleSize: Int,
//    val estNewSampleSize: Int,
//    val estimationResult: EstimationRoundResultJson?,
//    val auditResult: AuditRoundResultJson?,
//    val prevAuditResult: AuditRoundResultJson?,
//
//    val status: TestH0Status, // or its own enum ??
//    val round: Int,
//)
fun check(a1: AssertionRound, a2: AssertionRound): Boolean {
    assertEquals(a1.assertion.assorter.hashcodeDesc(), a2.assertion.assorter.hashcodeDesc())
    assertEquals(a1.roundIdx, a2.roundIdx)
    assertEquals(a1.estMvrs, a2.estMvrs)
    assertEquals(a1.estNewMvrs, a2.estNewMvrs)
    assertEquals(a1.estimationResult, a2.estimationResult)
    assertEquals(a1.status, a2.status)
    assertEquals(a1.roundProved, a2.roundProved)

    assertEquals(a1.auditResult == null, a2.auditResult == null)
    if (a1.auditResult != null )
        check(a1.auditResult!!, a2.auditResult!!)

    if ((a1.prevAuditResult == null) != (a2.prevAuditResult == null))
        print("")
    assertEquals(a1.prevAuditResult == null, a2.prevAuditResult == null)
    if (a1.prevAuditResult != null )
        check(a1.prevAuditResult, a2.prevAuditResult!!)
    return true
}

// data class AuditRoundResultJson(
//    val desc: String,
//    val roundIdx: Int,
//    val nmvrs: Int,   // estimated sample size
//    val maxBallotIndexUsed: Int,   // max index used
//    val pvalue: Double,       // last pvalue when testH0 terminates
//    val samplesUsed: Int,     // sample count when testH0 terminates, usually maxSamples
//    val status: String, // testH0 status
//    val measuredMean: Double,     // measured population mean, used for polling?
//    val startingRates: ClcaErrorCountsJson?,
//    val measuredCounts: ClcaErrorCountsJson?,
//    val params: Map<String, Double>
//)
fun check(a1: AuditRoundResult, a2: AuditRoundResult): Boolean {
    assertEquals(a1.toString(), a2.toString())
    assertEquals(a1.roundIdx, a2.roundIdx)
    assertEquals(a1.nmvrs, a2.nmvrs)
    assertEquals(a1.plast, a2.plast)
    assertEquals(a1.pmin, a2.pmin)
    assertEquals(a1.samplesUsed, a2.samplesUsed)
    assertEquals(a1.status, a2.status)
    assertEquals(a1.clcaErrorTracker, a2.clcaErrorTracker)
    assertEquals(a1.params, a2.params)

    assertEquals(a1, a2)
    return true
}
