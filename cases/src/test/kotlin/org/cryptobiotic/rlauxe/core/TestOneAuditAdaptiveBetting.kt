package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.core.CardPoolIF
import org.cryptobiotic.rlauxe.betting.BettingFn
import org.cryptobiotic.rlauxe.betting.BettingMart
import org.cryptobiotic.rlauxe.betting.ClcaErrorCounts
import org.cryptobiotic.rlauxe.betting.ClcaErrorRates
import org.cryptobiotic.rlauxe.betting.ClcaErrorTracker
import org.cryptobiotic.rlauxe.betting.GeneralAdaptiveBetting
import org.cryptobiotic.rlauxe.betting.GeneralOptimalLambda
import org.cryptobiotic.rlauxe.betting.TrackerImpl
import org.cryptobiotic.rlauxe.betting.populationMeanIfH0
import org.cryptobiotic.rlauxe.oneaudit.OneAuditClcaAssorter
import org.cryptobiotic.rlauxe.oneaudit.OneAuditRatesFromPools
import org.cryptobiotic.rlauxe.oneaudit.makeOneAuditTest
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.df
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.makeDeciles
import org.cryptobiotic.rlauxe.workflow.ClcaSampler
import org.cryptobiotic.rlauxe.workflow.Sampler
import kotlin.test.Test

class TestOneAuditAdaptiveBetting {

    @Test
    fun testOneAuditOptimalLambda() {
        val topdir = "$cases/corla/2020"
        val auditRecord = AuditRecord.read(topdir) as AuditRecord
        val config = auditRecord.config

        val firstRound = auditRecord.rounds.first()
        val contest569 = firstRound.contestRounds.find { it.id == 569 }!!
        val contestUA = contest569.contestUA
        val onlyAssertion: ClcaAssertion = contestUA.clcaAssertions.first()
        val oaCassorter = onlyAssertion.cassorter as OneAuditClcaAssorter

        val clcaConfig = config.round.clcaConfig!!

        val noerror=oaCassorter.noerror()
        val upper=oaCassorter.assorter.upperBound()
        val apriori = clcaConfig.apriori.makeErrorRates(noerror, upper)

        val bettingFn =
            GeneralAdaptiveBetting(
                contestUA.Npop,
                aprioriErrorRates = apriori,
                nphantoms = contestUA.contest.Nphantoms(),
                maxLoss = clcaConfig.maxLoss,
                oaAssortRates=oaCassorter.oaAssortRates, // OMG
                d = clcaConfig.d,
            )

        val tracker = ClcaErrorTracker(oaCassorter.noerror, oaCassorter.assorter.upperBound())
        val lam = bettingFn.bet(tracker)
        println("lamda = $lam")
        println()
    }

}