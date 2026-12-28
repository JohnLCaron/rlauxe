package org.cryptobiotic.rlauxe.co.county

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.co.state.CorlaStateContestInfoBuilder
import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.cvr.CorlaCountyCvrsIF
import org.cryptobiotic.rlauxe.irv.IrvContest
import org.cryptobiotic.rlauxe.irv.makeRaireContest
import org.cryptobiotic.rlauxe.irv.makeRaireOneAuditContest
import org.cryptobiotic.rlauxe.oneaudit.*
import org.cryptobiotic.rlauxe.persist.clearDirectory
import org.cryptobiotic.rlauxe.util.*
import kotlin.collections.forEach
import kotlin.collections.map
import kotlin.collections.set
import kotlin.io.path.Path
import kotlin.math.max
import kotlin.math.min

private val logger = KotlinLogging.logger("CorlaCountyElection")

enum class ElectionVariantEnum { Phantoms, OnePool, Styles, Sim }

class ElectionVariant(variantEnum: ElectionVariantEnum) {
    val phantoms = (variantEnum == ElectionVariantEnum.Phantoms)
    val onePool = (variantEnum == ElectionVariantEnum.OnePool)
    val styles = (variantEnum == ElectionVariantEnum.Styles)
    val sim = (variantEnum == ElectionVariantEnum.Sim)

    val auditType = if (sim || phantoms) AuditType.CLCA else AuditType.ONEAUDIT
    fun isClca() = auditType.isClca()
    fun isOA() = auditType.isOA()
}

// create election out of a single county. Creates AuditRecord, not CountyAuditRecord.
// by writing to disk, we can redo individual counties if needed, befire we do the state
class CorlaCountyElection(
    val countyInput: CountyInput,
    val stateInput: ElectionInput, // in order to do missing correctly, we need the countyTabs from stateInput,
    val stateContestInfoBuilder: CorlaStateContestInfoBuilder, // infos consistent across counties
    val mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    variantEnum: ElectionVariantEnum, // TODO
): ElectionBuilder {
    val variant = ElectionVariant(variantEnum)
    val county: String = countyInput.countyName
    val corlaCvrs: CorlaCountyCvrsIF

    val contests: List<ContestIF>
    val cards = mutableListOf<AuditableCard>()
    val mcards = mutableListOf<ManifestCard>()
    val cardPools = mutableListOf<CardPool>()
    val poolMap = mapOf("AGGREGATED" to 1, "missing" to 2)
    val cardStyles: List<StyleIF>
    val contestsUA: List<ContestWithAssertions>
    val ncards: Int


    init {
        // TODO add logging capture
        val countyCards = CountyCardsFromManifest(countyInput)
        corlaCvrs = countyCards.corlaCvrs
        val converter = CountyCardConverter(countyInput.countyName, countyCards, stateInput, stateContestInfoBuilder.infosByName)

        val countyAcTab = stateInput.countyTabsAllContests()[county]!!
        val convertedCountyAcTabs: Map<Int, ContestTabulation> = converter.convertToContestTabulation(countyAcTab) // TODO ncards not set

        val convertedCvrTabs = converter.convertTabs(countyCards.cvrTabs) // unredacted
        val convertedGroupTabs = converter.convertTabs(countyCards.groupTabs) // should be aggregated when exists

        // aggregated tabs arent missing
        val notmissing = if (countyCards.aggGroup == null) convertedCvrTabs else sumContestTabulations(listOf(convertedCvrTabs, convertedGroupTabs))

        // missingTabs = convertedCountyAcTabs - notmissing: votes cant go below zero
        val missingTabs: Map<Int, ContestTabulation> = subtractContestTabulationsZ(convertedCountyAcTabs, notmissing)

        var styleId = 3
        cardStyles = countyCards.countyStyles().map { cvrCardStyle ->
            CardStyle(county, cvrCardStyle.cardStyle, styleId++,
                converter.convertCountyIdSet(cvrCardStyle.contestIds).toList().toIntArray(),
                hasExactContests=true)
                .setNcards(cvrCardStyle.ncards)
        }
        val cardStyleMap = cardStyles.associate { it.name to it.id } + poolMap

        // need to iterate over CountyCards to fill in the counts
        // transform to canonical AuditableCards, all are in memory in cards
        val npops = mutableMapOf<Int, Int>() // count contests' population size
        var index = 1
        countyCards.iterator().forEach { countyCard ->
            val poolId = poolMap[countyCard.poolName]
            val card = AuditableCard.fromVotes(
                countyCard.imprintedId,
                county,
                countyCard.location,
                index++, 0, false,
                styleId = poolId ?: cardStyleMap[countyCard.style] ?: throw RuntimeException(" cant find style name '${countyCard.style}'"),
                votes = converter.convertCountyVotes(countyCard.votes),
                // poolId = poolMap[countyCard.poolName],
            )

            val mcard = ManifestCard.fromVotes(
                county=county,
                countyCard.imprintedId,
                countyCard.location,
                styleId = poolId ?: cardStyleMap[countyCard.style] ?: throw RuntimeException(" cant find style name '${countyCard.style}'"),
                phantom=false,
                votes = converter.convertCountyVotes(countyCard.votes),
            )

            // keep track of the contest populations
            convertedCountyAcTabs.keys.forEach { contestId ->
                if (card.hasContest(contestId)) {
                    val pop = npops.getOrDefault(contestId, 0)
                    npops[contestId] = pop + 1
                }
            }

            cards.add(card)
            mcards.add(mcard)
        }
        ncards = countyCards.manifestCount

        if (countyCards.aggGroup != null) {
            val hasExactContests = false // unless it has a single Style
            convertedGroupTabs.values.forEach { it.setNcards(countyCards.aggCount) } // finally know the ncards after reading county Cvr file
            cardPools.add(CardPool(county, countyCards.aggGroup.groupName, 1, hasExactContests, convertedGroupTabs, countyCards.aggCount))
        }

        // countyTab doesnt know ncards per contest: notmissing knows, but missing doesnt know, so here is an estimation
        // TODO if no missing, can just use notmissing ncards?
        val estNcardsByContest = estNcardsByContest(notmissing, missingTabs, countyCards.manifestCount)
        contests = makeContests(stateContestInfoBuilder.infos, convertedCountyAcTabs, estNcardsByContest) // .associate { it.id to it }

        if (countyCards.missingCount > 0) {
            val hasExactContests = false // unless it has a single Style
            cardPools.add(CardPool(county, "missing", 2, hasExactContests, missingTabs, countyCards.missingCount))
        }

        contestsUA = makeContestWAs(
            contests, npops, emptyMap(), cardPools,
            variant
        )
    }

    override fun electionInfo() =
        ElectionInfo(
            countyInput.electionName,
            variant.auditType,
            ncards(),
            contestsUA.size,
            true,
            mvrSource = mvrSource
        )

    override fun contestsUA() = contestsUA
    override fun cardStyles() = cardPools + cardStyles // cardPools are also styleIFs
    override fun cardPools() = cardPools
    override fun unsortedMvrsInternal() = null
    override fun unsortedMvrsExternal() = null

    override fun cards() = Closer(cards.iterator())
    override fun mcards() = Closer(mcards.iterator())
    override fun ncards() = ncards

    fun makeContests(
        infos: Map<Int, ContestInfo>,
        countyTabs: Map<Int, ContestTabulation>,
        estNcardsByContest: Map<Int, Int>
    ): List<ContestIF> {

        val contests = mutableListOf<ContestIF>()
        countyTabs.forEach { (contestId, contestTab) ->
            val info = infos[contestId]!!
            val ncards = estNcardsByContest[contestId]!!
            val candVotes: Map<Int, Int> = contestTab.votes.filter { info.candidateIds.contains(it.key) } // remove Write-Ins
            if (ncards > 0) { //  && candVotes.values.sum() <= info.voteForN * ncards) {
                // info.metadata["PoolPct"] = (100.0 * poolTotalCards / useNc).toInt().toString()
                val contest = if (info.isIrv) // TODO IRV
                    IrvContest(info, winners = listOf(0), ncards, Ncast = ncards, undervotes = 0) // TODO IRV this is fake...
                else
                    Contest(info, candVotes, ncards, ncards)
                contests.add(contest)
            }
        }
        return contests
    }
}

fun makeContestWAs(
    contests: List<ContestIF>,
    npopMap: Map<Int, Int>,
    allIrvTabs: Map<Int, ContestTabulation>, // all tabs for IRV contests
    oneAuditPools: List<CardPool>,
    variant: ElectionVariant,
    // hasStyle: Boolean,
): List<ContestWithAssertions> {
    val contestsUAs = mutableListOf<ContestWithAssertions>()

    val regular = ContestWithAssertions.make(contests.filter { !it.isIrv() }, npopMap, true)
    if (variant.isOA()) setPoolAssorterAverages(regular, oneAuditPools)
    contestsUAs.addAll(regular)

    // TODO IRV
    contests.filter { it.isIrv() }.forEach {
        // assumes contestTab.irvVotes are present
        val irvContest = if (!variant.isOA())
            makeRaireContest(it.info(), allIrvTabs[it.id]!!, it.Nc(), Nbin=npopMap[it.id]!!)
        else
            makeRaireOneAuditContest(it.info(), allIrvTabs[it.id]!!, it.Nc(), Nbin=npopMap[it.id]!!, oneAuditPools)

        contestsUAs.add(irvContest)
    }

    return contestsUAs
}

///////////////////////////////////////////////////////////////////////////
// TODO sometimes we know the redacted styles, so can calculate ncards directly
// meanwhile, down the rabbit hole again
// estimate ncards(county, contest), return contestId -> ncards
// are we adding in the unredactedCvrTabs ? cause we have an exact count there
fun estNcardsByContest(notmissing: Map<Int, ContestTabulationIF>, missing: Map<Int, ContestTabulation>,
                       manifestCount: Int): Map<Int, Int> {
    val ncardsByContest = mutableMapOf<Int, Int>() // contestId, adjust
    notmissing.forEach { ncardsByContest[it.key] = it.value.ncards() }

    // estimate redacted cards by assuming that the undervote Pct in the redacted Groups is the same as in the unredacted CVRs
    val undervotePct: Map<Int, Double> = notmissing.mapValues {
        // assume that the undervote Pct in the redacted Groups is the same as in the unredacted CVRs
        if (it.value.nvotes() == 0) 0.0 else it.value.undervotes() / (it.value.ncards().toDouble() * it.value.voteForN)
    }

    missing.forEach { (id, tab) ->
        val pct = undervotePct[id] ?: 0.0
        val notmiss = notmissing[id]?.ncards() ?: 0

        // but it cant use more cards then there are
        // notmissing.cards + (missing.nvotes + missing.undervotes) / tab.voteForN < totalCvrs
        // (missing.nvotes + missing.undervotes) < (totalCvrs - notmissing.cards) * tab.voteForN
        // (1 + pct) < ((totalCvrs - notmissing.cards) * tab.voteForN) / missing.nvotes
        // pct < ((totalCvrs - notmissing.cards) * tab.voteForN) / missing.nvotes - 1
        val missingVotes = tab.nvotes().toDouble()
        val maxPct = ((manifestCount - notmiss) * tab.voteForN) / missingVotes - 1.0
        val usePct = max(0.0, min(pct, maxPct))

        // we are changing the redactedTab directly
        val nv = tab.nvotes()
        val uvd = tab.nvotes() * usePct
        tab.undervotes = roundDown(tab.nvotes() * usePct)
        val nvd = (tab.nvotes() + uvd) / tab.voteForN.toDouble() // rounding down so we dont go over nc
        tab.ncardsTabulated = roundDown(nvd)
        val accum = ncardsByContest.getOrDefault(id, 0) // dont think we need to accum?
        ncardsByContest[id] = tab.ncardsTabulated + accum
        if (ncardsByContest[id]!!  > manifestCount) {
            logger.warn { "$id: ncards ${ncardsByContest[id]}  > ${manifestCount} manifestCount"}
        }
    }

    return ncardsByContest
}

////////////////////////////////////////////////////////////////////
// variant.Sim: CLCA with simulated cvrs for the redacted groups
// variant.Styles: OneAudit with redacted cards in a multiple pools by style
// variant.OnePool: OneAudit with redacted cards in a single pool
// variant.Phantoms: OneAudit with redacted cards set to isPhantom

fun createCorlaCountyElection(
    countyInput: CountyInput,
    stateInput: ElectionInput,
    topdir: String,
    creation: AuditCreationConfig,
    roundConfig: AuditRoundConfig,
    mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    hasStyle: Boolean = true, // TODO wtf ??
    variant: ElectionVariantEnum,
    startFirstRound: Boolean = false,
 ) {
    val stopwatch = Stopwatch()

    clearDirectory(Path(topdir))
    Logging.addFileAppender("cases", "$topdir/logs.log")
    logger.info {"-------------- createCorlaCountyElection ${countyInput.electionName} in $topdir"}

    val contestInfoBuilder = CorlaStateContestInfoBuilder(stateInput)
    val election = CorlaCountyElection(countyInput, stateInput, contestInfoBuilder, mvrSource = mvrSource, variant)

    createElectionRecord(election, topdir = topdir)

    val config = Config(election.electionInfo(), creation, roundConfig)
    createAuditRecord(config, election, topdir = topdir)

    if (startFirstRound) {
        val result = startFirstRound(topdir)
        if (result.isErr) logger.error { result.toString() }
    }

    logger.info{"createCorlaCountyElection took $stopwatch"}
}