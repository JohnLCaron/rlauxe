package org.cryptobiotic.create

import org.cryptobiotic.rlauxe.workflow.*

import org.cryptobiotic.rlauxe.cli.RunRlaRoundCli
import org.cryptobiotic.rlauxe.cli.StartAuditFirstRoundCli
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.co.county.ElectionVariantEnum
import org.cryptobiotic.rlauxe.co.election.*
import org.cryptobiotic.rlauxe.co.state.createCorlaStateElection
import org.cryptobiotic.rlauxe.util.Logging
import kotlin.test.Test

class CorlaStateElections {

    @Test
    fun create2026() {
        val stateInput = Co2026G()

        createCorlaStateElection(
            topdir = "$cases/corla/2026",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .03), // Probably simulated CLCA
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.OnePool,
            alreadyMadeCounties = false,
            startFirstRound = false,
        )
    }

    @Test
    fun create2026p() {
        val stateInput = Co2026P()

        createCorlaStateElection(
            topdir = "$cases/corla/2026p",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .03),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.OnePool,
            alreadyMadeCounties = false,
        )
    }

    @Test
    fun create2026pm() { // TODO
        val stateInput = Co2026PwithCvrs()

        createCorlaStateElection(
            topdir = "$cases/corla/2026pm",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .03),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.OnePool,
            alreadyMadeCounties = false,
        )
    }

    @Test
    fun create2024() {
        val stateInput = Co2024G()

        createCorlaStateElection(
            topdir = "$cases/corla/2024sim",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.CLCA, riskLimit = .03),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.Sim,
            alreadyMadeCounties = false,
            startFirstRound = false,
        )
    }

    @Test
    fun create2023() {
        val stateInput = Co2023()

        createCorlaStateElection(
            topdir = "$cases/corla/2023",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.CLCA, riskLimit = .03),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.Sim,
            alreadyMadeCounties = false,
            startFirstRound = false,
        )
    }

    @Test
    fun create2020sim() {
        val stateInput = Co2020Gsim()

        createCorlaStateElection(
            topdir = "$cases/corla/2020sim",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.CLCA, riskLimit = .04),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.Sim,
            alreadyMadeCounties = false,
        )
    }

    // create from scratch: 16-32 min on HP
    @Test
    fun create2020() {
        val stateInput = Co2020G()
        createCorlaStateElection(
            topdir = "$cases/corla/2020",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .04),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.OnePool,
            startFirstRound = true,
            alreadyMadeCounties = false,
        )
    }

    @Test
    fun startFirstRound() {
        val topdir = "$cases/corla/2020"
        Logging.addFileAppender("cases", "$topdir/logs.log")
        StartAuditFirstRoundCli.main(
            arrayOf(
                "-in", topdir,
                // "--onlyTask", "472-test",
            )
        )
    }

    @Test
    fun runRound() {
        val topdir = "$cases/corla/2020"
        Logging.addFileAppender("cases", "$topdir/logs.log")
        RunRlaRoundCli.main(
            arrayOf(
                "-in", topdir,
            )
        )
    }

    @Test
    fun resample() {
        val topdir = "$cases/corla/2020"
        Logging.addFileAppender("cases", "$topdir/logs.log")
        resampleAndSaveResults(topdir)
    }

    /*
@Test
fun createAll2020Variants() {
    val stateInput = Statewide2020General()

    createCorlaStateVariants(
        toptopdir = top2020dir,
        stateInput=stateInput,
        riskLimit=.04,
    )
}

@Test
fun createAll2026pVariants() {
    val stateInput = Co2026PwithCvrs()

    createCorlaStateVariants(
        toptopdir = top2026pdir,
        stateInput=stateInput,
        riskLimit=.03,
    )
}


fun createCorlaStateVariants(toptopdir: String, stateInput: ElectionInput, riskLimit: Double) {
    // redacted ballots are simulated
    createCorlaStateElection(
        topdir = "$toptopdir/sim",
        stateInput,
        creation = AuditCreationConfig(AuditType.CLCA, riskLimit = riskLimit),
        roundConfig = corlaRoundSettings(),
        variant = ElectionVariantEnum.Sim,
    )

    // redacted ballots are turned into phantoms
    createCorlaStateElection(
        topdir = "$toptopdir/phantoms",
        stateInput,
        creation = AuditCreationConfig(AuditType.CLCA, riskLimit = riskLimit),
        roundConfig = corlaRoundSettings(),
        variant = ElectionVariantEnum.Phantoms,
    )

    // the ballots for each redacted group are placed in one pool
    createCorlaStateElection(
        topdir = "$toptopdir/onepool",
        stateInput,
        creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = riskLimit),
        roundConfig = corlaRoundSettings(),
        variant = ElectionVariantEnum.OnePool,
    )

    // the ballots for each redacted group are placed in seperate pools.
    // to use this the redacted ballots would have to be identified by ballot style and identifier.
    /* createCorlaStateElection(
        topdir = "$toptopdir/styles",
        stateInput,
        creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .04),
        roundConfig = corlaRoundSettings(),
        variant = ElectionVariantEnum.Styles,
    ) */
}

@Test
fun compareToPhantoms() {
    compareVariants(top2020dir, "phantoms", listOf("sim", "onepool"))
}

@Test
fun compareToSim() {
    compareVariants(top2020dir, "sim", listOf("phantoms", "onepool"))
}

@Test
fun testStartNewRound() {
    val fromtopdir = "$top2020dir/onepool"
    startFirstRound(fromtopdir)
} */
}

fun corlaRoundSettings(year: String): AuditRoundConfig {
    val errorRate = if (year == "2020") 0.0011 else null
    return AuditRoundConfig(
        SimulationControl(nsimTrials = 10, estPercentile = listOf(50, 80), errorRate=errorRate),
        ContestSampleControl(minRecountMargin = .005, minMargin = 0.005, minSize = 10, maxSamplePct = .50),
        ClcaConfig(), null)
}