package org.cryptobiotic.rlauxe.workflow

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.betting.TausRates
import org.cryptobiotic.rlauxe.util.OurPrng
import org.cryptobiotic.rlauxe.util.Prng
import org.cryptobiotic.rlauxe.util.currentVersion
import org.cryptobiotic.rlauxe.util.secureRandom
import kotlin.Double

// TODO each StatewideInput could set its standard config....

data class Config(
    val election: ElectionInfo,
    val creation: AuditCreationConfig,
    val round: AuditRoundConfig,
    val version: String = currentVersion,  // how do we get library version from file ??
) {
    val auditType = election.auditType
    val isClca = auditType == AuditType.CLCA
    val isOA = auditType == AuditType.ONEAUDIT
    val isPolling = auditType == AuditType.POLLING
    val isUniform = round.sampling.sampling == Sampling.uniform
    val sampleLimit = round.sampling.contestSampleCutoff
    val maxSamples = round.sampling.auditSampleCutoff

    init {
        require(creation.auditType == election.auditType) {"creation.auditType must equal electionInfo.auditType"}
    }

    val simulation = round.simulation
    val sampling = round.sampling
    val riskLimit = creation.riskLimit
    val seed = creation.seed
    val mvrSource = election.mvrSource

    // only used in PersistedMvrManagerSimulated
    fun mvrFuzzPct(): Double {
        return when (auditType) {
            AuditType.POLLING -> 0.0
            AuditType.CLCA, AuditType.ONEAUDIT -> round.clcaConfig!!.fuzzMvrs  ?: 0.0
        }
    }

    fun replaceClcaConfig(clcaConfig: ClcaConfig): Config {
        return Config(this.election, this.creation, this.round.copy(clcaConfig = clcaConfig), this.version)
    }

    fun replaceSeed(seed: Long): Config {
        return Config(this.election, this.creation.copy(seed = seed.toHexString()), this.round, this.version)
    }

    // can only use once, then must recreate
    fun createPrng() = creation.createPrng()

    override fun toString() = buildString {
        appendLine("Config(")
        appendLine("  $election, ")
        appendLine("  $creation, ")
        appendLine("  $sampling)")
        appendLine("  $simulation, ")
        if (round.clcaConfig != null) appendLine("  ${round.clcaConfig} )")
        if (round.pollingConfig != null) appendLine("  ${round.pollingConfig} )")
    }
    fun show() = buildString {
        appendLine("Config(")
        //         return "ElectionInfo(electionName='$electionName', auditType=$auditType, totalCardCount=$totalCardCount, contestCount=$contestCount, cvrsContainUndervotes=$cvrsContainUndervotes, pollingMode=$pollingMode, mvrSource=$mvrSource, metadata=$metadata)"
        appendLine("  electionName='${election.electionName}'")
        election.metadata.forEach{ appendLine("  ${it}") }
        appendLine("  auditType='${election.auditType}'")
        appendLine()
        appendLine("  $election, ")
        appendLine("  $creation, ")
        appendLine("  $sampling)")
        appendLine("  $simulation, ")
        if (round.clcaConfig != null) appendLine("  ${round.clcaConfig} )")
        if (round.pollingConfig != null) appendLine("  ${round.pollingConfig} )")
        appendLine()
        appendLine("  totalCardCount='${election.totalCardCount}'")
        appendLine("  contestCount='${election.contestCount}'")
    }

    companion object {

        fun from(auditType: AuditType,
                 riskLimit:Double= .05,
                 nsimTrials:Int=10,
                 simFuzzPct: Double? = null,
                 fuzzMvrs:Double? = null,
                 contestSampleCutoff:Int? = if (auditType.isPolling()) 10000 else 2000,
                 apriori: TausRates = TausRates(emptyMap()),
                 mvrSource: MvrSource = if (auditType.isClca())
                      MvrSource.testClcaSimulated else MvrSource.testPrivateMvrs): Config {

            return from(
                ElectionInfo.forTest(auditType, mvrSource),
                riskLimit, nsimTrials, simFuzzPct, fuzzMvrs, contestSampleCutoff, apriori)
        }

        fun from(electionInfo: ElectionInfo,
                 riskLimit:Double= .05,
                 nsimTrials:Int=10,
                 simFuzzPct: Double? = null,
                 fuzzMvrs:Double? = null,
                 contestSampleCutoff:Int? = if (electionInfo.auditType.isPolling()) 10000 else 2000,
                 apriori: TausRates = TausRates(emptyMap()),
           ): Config {

            return if (electionInfo.auditType.isPolling()) forPolling(electionInfo,
                riskLimit, nsimTrials, simFuzzPct, contestSampleCutoff)
            else forClca(electionInfo,
                riskLimit, nsimTrials, simFuzzPct, fuzzMvrs, contestSampleCutoff, apriori)
        }

        fun forClca(electionInfo: ElectionInfo,
                    riskLimit:Double= .05,
                    nsimTrials:Int= 10,
                    simFuzzPct: Double? = null,
                    fuzzMvrs:Double? = null,
                    contestSampleCutoff:Int?= 2000,
                    apriori: TausRates = TausRates(emptyMap()),
            ): Config {
            val creation = AuditCreationConfig(electionInfo.auditType, riskLimit=riskLimit)
            val round = AuditRoundConfig(
                SimulationControl(nsimTrials=nsimTrials, simFuzzPct=simFuzzPct),
                ContestSampleControl(contestSampleCutoff=contestSampleCutoff),
                ClcaConfig(fuzzMvrs=fuzzMvrs, apriori=apriori),
                null
            )
            return Config(electionInfo, creation, round)
        }

        fun forPolling(electionInfo: ElectionInfo,
                       riskLimit:Double= .05,
                       nsimTrials:Int=10,
                       simFuzzPct: Double? = null,
                       contestSampleCutoff:Int? = 10000,
        ): Config {
            val creation = AuditCreationConfig(electionInfo.auditType, riskLimit=riskLimit)
            val round = AuditRoundConfig(
                SimulationControl(nsimTrials=nsimTrials, simFuzzPct=simFuzzPct),
                ContestSampleControl(contestSampleCutoff=contestSampleCutoff),
                null,
                PollingConfig()
            )
            return Config(electionInfo, creation, round)
        }

        fun changeAuditType(org: Config, auditType: AuditType): Config {
            val election = org.election.copy( auditType=auditType)
            val creation = org.creation.copy( auditType=auditType)

            return Config(election, creation, org.round, org.version)
        }
    }
}


//// commit at createElectionRecord()

enum class AuditType { POLLING, CLCA, ONEAUDIT;
    fun isClca() = (this == CLCA)
    fun isOA() = (this == ONEAUDIT)
    fun isPolling() = (this == POLLING)
}

enum class PollingMode { withPools, withBatches, withoutBatches;
    fun withPools() = (this == withPools)
    fun withBatches() = (this == withBatches)
    fun withoutBatches() = (this == withoutBatches)
}

enum class MvrSource {
    real,               // sampleMvrs$round.csv must be written from external program.
    testPrivateMvrs,    // sampleMvrs$round.csv are taken from private/sortedMvrs.csv
    testClcaSimulated,  // use PersistedMvrManagerSimulated to fuzz the mvrs on the fly (clca only)
}

// what information cannot be changed by the auditors?
data class ElectionInfo(
    val electionName: String,
    val auditType: AuditType,
    val totalCardCount: Int,    // total cards in the election
    val contestCount: Int,

    val cvrsContainUndervotes: Boolean = true, // TODO implement cvrsContainUndervotes = false
    // val poolsHaveOneCardStyle: Boolean? = null, // TODO dont seem to be using this; instead its set indididually on pool/batch
    val pollingMode: PollingMode? = null, // TODO also needed for cvrsContainUndervotes = false ? Maybe "BatchesMode ??

    val mvrSource: MvrSource =
        if (auditType.isClca()) MvrSource.testClcaSimulated else MvrSource.testPrivateMvrs,
 ) {
    val metadata = mutableMapOf<String, String>() // downside its not in equals

    init {
        if (mvrSource == MvrSource.testClcaSimulated && auditType.isPolling()) {
            throw RuntimeException("MvrSource must be CLCA or OneAudit")
        }
        if (pollingMode == null && auditType.isPolling()) {
            throw RuntimeException("Polling Audits must set pollingMode")
        }
    }

    fun addMetadata(key: String, value:String): ElectionInfo {
        metadata[key] = value
        return this
    }

    override fun toString(): String {
        return "ElectionInfo(electionName='$electionName', auditType=$auditType, totalCardCount=$totalCardCount, contestCount=$contestCount, cvrsContainUndervotes=$cvrsContainUndervotes, pollingMode=$pollingMode, mvrSource=$mvrSource, metadata=$metadata)"
    }

    companion object {
        fun forTest(auditType: AuditType, mvrSource: MvrSource) =
            ElectionInfo("testing", auditType, 42, 1, mvrSource=mvrSource,
                pollingMode = if (auditType.isPolling()) PollingMode.withBatches else null)
    }
}

//// commit at createAuditRecord(), after seed has been chosen

data class AuditCreationConfig(
    val auditType: AuditType, // must agree with ElectionInfo
    val riskLimit: Double = 0.05, // TODO eliminate default value

    // allow OurPrng or CorlaPrng
    val seed: String = secureRandom.nextLong().toString(radix=16), // TODO not part of configuration
    val prng: String = "OurPrng", // "OurPrng" or "CorlaPrng"
    val maximum: Int? = null,

    val riskMeasuringSampleLimit: Int? = null, // the number of samples we are willing to audit; this turns the audit into a "risk measuring" audit
    val other: Map<String, String> = emptyMap(),    // soft parameters
) {
    fun isRiskMeasuringAudit() = riskMeasuringSampleLimit != null
    fun seed() = seed.toLong(radix=16)

    fun createPrng(): Prng {
        return when (prng) {
            "OurPrng" -> OurPrng(this.seed.toLong(radix=16))
            // class CorlaPrng(
            //    val seed: String, // at least of length MININUM_SEED_LENGTH and whose contents must only be digits.
            //    val with_replacement: Boolean, // True if we should "replace" drawn numbers once they are drawn
            //    val my_minimum: Int,
            //    val my_maximum: Int
            //    val corlaPRNG = CorlaPrng("49006417086137856424", true, 1, 1_444_047)
            // TODO is with_replacement = true going to screw everything up ??
            // actually, we cant drop this in because Corla uses uniform sampling within the county...
            // "CorlaPrng" -> CorlaPrng(this.seed, 1, this.maximum!!)
            else -> throw RuntimeException("Prng $prng is not supported")
        }
    }

    companion object {
        fun fromSeed(auditType: AuditType, // must agree with ElectionInfo
                     riskLimit: Double,
                     seed: Long) = AuditCreationConfig(auditType, riskLimit,  )
    }
}

//// can configure each round seperately; commit when each round has been audited

data class AuditRoundConfig(
    val simulation: SimulationControl,
    val sampling: ContestSampleControl,
    val clcaConfig: ClcaConfig?,
    val pollingConfig: PollingConfig? = null,
    val other: Map<String, String> = emptyMap(),    // soft parameters
) {
    companion object {
        val CLCA = AuditRoundConfig(SimulationControl(), ContestSampleControl(), ClcaConfig(), null)
        val POLLING = AuditRoundConfig(SimulationControl(),
            ContestSampleControl(contestSampleCutoff=20000, auditSampleCutoff=100_000), null, PollingConfig())

        fun standard(auditType: AuditType) = if (auditType.isPolling()) POLLING else CLCA
    }
}

// optimistic: round 1 assume no errors, subsequent rounds use measured error rates
// reglar" old estimateSampleSizes(), deprecated
enum class SimulationStrategy { regular, optimistic  }

data class SimulationControl(
    val nsimTrials: Int = 20, // number of simulation estimation trials
    val estPercentile: List<Int> = listOf(50, 80), // use this percentile of the distribution of estimated sample sizes
    val simFuzzPct: Double? = null, // for estimation fuzzing
    val simulationStrategy: SimulationStrategy = SimulationStrategy.optimistic,
    val errorRate: Double? = null, // introduce random errors between mvr and cvr at this rate
) {
    fun percentile(roundIdx: Int): Int {
        return when {
            estPercentile.isEmpty() -> 50   // optimistic I guess
            estPercentile.size >= roundIdx -> estPercentile[roundIdx-1]  // roundIdx is 1 based
            estPercentile.size < roundIdx -> estPercentile.last()
            else -> throw RuntimeException("cant happen")
        }
    }
}

// TODO is hasStyle really card specific? contest? audit?
//    is it the same as "consistentSampling" or something else ??
//    could you sample different contest different?
enum class Sampling { consistent, uniform }  // TODO move to ElectionInfo? or Contest? probably not Card


// at each round the EA manually reviews the removed contests; these parameters automate that for testing and simulation
data class ContestSampleControl(
    //// checkContestsCorrectlyFormed: preAuditStatus
    val minRecountMargin: Double = 0.005, // do not audit contests less than this recount margin
    val minMargin: Double = 0.0, // do not audit contests less than this margin TODO really it should be noerror for clca?
    val minSize: Int? = 10, // do not audit contests with Nc less than this

    //// consistentSampling: contestRound.status, depends on having estimation
    val maxSamplePct: Double = 0.25, // do not audit contests with (estimated nmvrs / Npop) greater than this
    val contestSampleCutoff: Int? = null, // max number of cvrs for any one contest, set to null to use all
    val auditSampleCutoff: Int? = null, // max number of cvrs in the audit, set to null to use all

    // soft parameters
    val other: Map<String, String> = emptyMap(),    // soft parameters to ease migration

    val sampling: Sampling = Sampling.consistent
) {

    init {
        if (sampling != Sampling.consistent) {
            logger.error{"Only supporting consistent sampling right now"}
            throw RuntimeException("Sampling should be consistent")
        }
    }

    /* fun removeMaxContests(): Int? {
        val stringValue = other[removeMaxContests] ?: return null
        try {
            val intValue = stringValue.toInt()
            return intValue
        } catch (e: NumberFormatException) {
            logger.error { "removeMaxContests cant parse '$stringValue' as Int"}
            return null
        }
    } */

    companion object {
        val removeMaxContests = "removeMaxContests"
        val NONE = ContestSampleControl(0.0, 0.0, null, 0.0, null, null, emptyMap())
        private val logger = KotlinLogging.logger("ContestSampleControl")
    }
}

data class PollingConfig(
    val d: Int = 100,  // shrinkTrunc weight
)

enum class ClcaStrategyType { generalAdaptive }
data class ClcaConfig(
    val strategy: ClcaStrategyType = ClcaStrategyType.generalAdaptive,
    val fuzzMvrs: Double? = null, // used by PersistedMvrManagerSimulated to fuzz mvrs when persistedWorkflowMode=testSimulate
    val d: Int = 100,  // shrinkTrunc weight for error rates
    val maxLoss: Double = 1.0 / 1.03905,  // max loss on any one bet, 0 < maxLoss < 1 //  = .9624 from Corla gamma = 1.03905;
                                          // SHANGRLA has gamma = 1.1 which gives .9 ~ 1/1.1
    val apriori: TausRates = TausRates(emptyMap()), // these must be the normalized rates; multiply by
)



