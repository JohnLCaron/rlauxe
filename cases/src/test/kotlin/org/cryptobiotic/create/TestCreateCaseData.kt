package org.cryptobiotic.create

import org.cryptobiotic.rlauxe.belgium.belgiumInput
import org.cryptobiotic.rlauxe.belgium.createOneBelgiumContest
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.cli.CreateCaseData
import org.cryptobiotic.rlauxe.co.county.ElectionVariantEnum
import org.cryptobiotic.rlauxe.co.election.Co2023
import org.cryptobiotic.rlauxe.co.state.createCorlaStateElection
import org.cryptobiotic.rlauxe.util.Locations.auditcenter
import org.cryptobiotic.rlauxe.workflow.AuditCreationConfig
import org.cryptobiotic.rlauxe.workflow.AuditType
import kotlin.test.Test

/*
    --case, -case -> belgium boulder corla sf2024 (always required) { String }
    --toptopdir, -toptopdir -> topmost output directory (always required) { String }
    --cvrExport, -cvrExport [false] -> create cvrExport.csv from CVR_Export_20241202143051.zip
    --auditType, -type [oa] -> oa clca { String }

    val cases = "/home/stormy/datadrive/rla/cases"
 */
// TODO add this to the "complete coverage calculation"
class TestCreateCaseData {

    @Test
    fun createOneBelgiumElection() {
        val year = 2019
        val toptopdir = "$cases/belgium/belgium$year"
        val belgiumInput = belgiumInput(year)

        val name = "BrabantWallon"
        createOneBelgiumContest(
            year,
            name,
            toptopdir,
            contestId = 11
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

}