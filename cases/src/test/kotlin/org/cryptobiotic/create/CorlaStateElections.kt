package org.cryptobiotic.create

import org.cryptobiotic.rlauxe.audit.AuditCreationConfig
import org.cryptobiotic.rlauxe.audit.AuditRoundConfig
import org.cryptobiotic.rlauxe.audit.AuditType
import org.cryptobiotic.rlauxe.audit.ClcaConfig
import org.cryptobiotic.rlauxe.audit.ContestSampleControl
import org.cryptobiotic.rlauxe.audit.SimulationControl
import org.cryptobiotic.rlauxe.cli.RunRlaRoundCli
import org.cryptobiotic.rlauxe.cli.StartAuditFirstRoundCli
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.corlaCounty.ElectionVariantEnum
import org.cryptobiotic.rlauxe.corla.createCorlaStateElection
import org.cryptobiotic.rlauxe.co.input.Co2020G
import org.cryptobiotic.rlauxe.co.input.Co2020Gsim
import org.cryptobiotic.rlauxe.co.input.Co2024G
import org.cryptobiotic.rlauxe.co.input.Co2026G
import org.cryptobiotic.rlauxe.corlaInput.Statewide2020Redacted
import org.cryptobiotic.rlauxe.corlaInput.Statewide2024General
import org.cryptobiotic.rlauxe.corlaInput.Statewide2026General
import org.cryptobiotic.rlauxe.corlaInput.Statewide2026Primary
import org.cryptobiotic.rlauxe.corlaInput.Statewide2026PwithCvrs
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
        val stateInput = Statewide2026Primary()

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
        val stateInput = Statewide2026PwithCvrs()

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
    fun create2020r() {
        val stateInput = Statewide2020Redacted()

        createCorlaStateElection(
            topdir = "$cases/corla/2020r",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .04),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.OnePool,
            alreadyMadeCounties = false,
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

    @Test
    fun create2020() {
        val stateInput = Co2020G()
        createCorlaStateElection(
            topdir = "$cases/corla/2020",
            stateInput=stateInput,
            creation = AuditCreationConfig(AuditType.ONEAUDIT, riskLimit = .04),
            roundConfig = corlaRoundSettings(stateInput.year),
            variant = ElectionVariantEnum.OnePool,
            alreadyMadeCounties = true,
        )
    }

    @Test
    fun startFirstRound() {
        StartAuditFirstRoundCli.main(
            arrayOf(
                "-in", "$cases/corla/2024sim",
                // "--onlyTask", "172-test",
            )
        )
    }

    @Test
    fun runRound() {
        RunRlaRoundCli.main(
            arrayOf(
                "-in", "$cases/corla/2020",
            )
        )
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
    val stateInput = Statewide2026PwithCvrs()

    createCorlaStateVariants(
        toptopdir = top2026pdir,
        stateInput=stateInput,
        riskLimit=.03,
    )
}


fun createCorlaStateVariants(toptopdir: String, stateInput: StatewideInput, riskLimit: Double) {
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