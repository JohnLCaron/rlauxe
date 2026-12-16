package org.cryptobiotic.rlauxe.oneaudit

import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.audit.CardPoolBuilder
import org.cryptobiotic.rlauxe.audit.CardPoolIF
import org.cryptobiotic.rlauxe.audit.StyleIF
import org.cryptobiotic.rlauxe.audit.mvrsToAuditableCardsList
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.estimate.COUNTY
import org.cryptobiotic.rlauxe.estimate.Vunder
import org.cryptobiotic.rlauxe.estimate.makeCvrsForOnePoolV
import org.cryptobiotic.rlauxe.util.*
import kotlin.Int

// TODO must stop using CVRs
data class ContestMvrCardAndPops(
    val contestUA: ContestWithAssertions,
    val mvrs: List<Cvr>,
    val cards: List<AuditableCard>,
    val pools: List<CardPool>,
)

// TODO overly complicated; refactor
// simulate OneAudit Contest with extra cards in pool, to get Npop > Nc, and test hasStyle
fun makeOneAuditTest(
    margin: Double,
    Nc: Int,
    cvrFraction: Double,
    undervoteFraction: Double,
    phantomFraction: Double,
    extraInPool: Int = 0,
): ContestMvrCardAndPops {
    val nvotes = roundToClosest(Nc * (1.0 - undervoteFraction - phantomFraction))
    val winner = roundToClosest((margin * Nc + nvotes) / 2)
    val loser = nvotes - winner
    return makeOneAuditTest(winner, loser, cvrFraction, undervoteFraction, phantomFraction, extraInPool)
}

// two candidate contest, with specified total votes
// divide into two stratum based on cvrPercent
fun makeOneAuditTest(
    winnerVotes: Int,
    loserVotes: Int,
    cvrFraction: Double,
    undervoteFraction: Double,
    phantomFraction: Double,
    extraInPool: Int = 0,
): ContestMvrCardAndPops {

    require(cvrFraction > 0.0)

    val info1 = ContestInfo(
        "OneAuditTest", 1,
        mapOf(
            "winner" to 0,
            "loser" to 1,
        ),
        SocialChoiceFunction.PLURALITY,
        nwinners = 1,
    )
    val info2 = ContestInfo(
        "OneContestExtra", 2,
        mapOf(
            "winner" to 0,
            "loser" to 1,
        ),
        SocialChoiceFunction.PLURALITY,
        nwinners = 1,
    )
    val infos = mapOf(1 to info1, 2 to info2)

    val nvotes = winnerVotes + loserVotes
    val Nc = roundToClosest(nvotes / (1.0 - undervoteFraction - phantomFraction))
    val Np = roundToClosest(Nc * phantomFraction)
    val Ncast = Nc - Np

    val cvrSize = roundToClosest(Ncast * cvrFraction)
    val noCvrSize = Ncast - cvrSize
    require(cvrSize + noCvrSize == Ncast)

    // reported results for the two strata
    val nvotesCvr = nvotes * cvrFraction
    val winnerCvr = roundToClosest(winnerVotes * cvrFraction)
    val loserCvr = roundToClosest(nvotesCvr - winnerCvr)

    val winnerPool = winnerVotes - winnerCvr
    val loserPool = loserVotes - loserCvr

    val cvrVotes = mapOf(0 to winnerCvr, 1 to loserCvr)
    val votesNoCvr = mapOf(0 to winnerPool, 1 to loserPool)
    val votesCvrSum = cvrVotes.values.sum()
    val votesPoolSum = votesNoCvr.values.sum()

    val undervotes = undervoteFraction * Nc
    val cvrUndervotes = roundToClosest(undervotes * cvrFraction)
    val poolUnderVotes = roundToClosest(undervotes - cvrUndervotes)

    val poolNcards = votesPoolSum + poolUnderVotes
    // a single pool
    /* val pool = OneAuditPoolFromBallotStyle(
            "pool42",
            42, // poolId
            voteTotals = mapOf(1 to ContestTabulation(info1, votesNoCvr, ncards=noCvrSize)),
            hasExactContests = false,
            infos = infos,
        )
    pool.adjustCards = poolUnderVotes */

    val poolb = CardPoolBuilder.fromMinVotesNeeded(CardStyle.fromCvrStyle.county, "pool42", 42, /* poolId */ hasExactContests = false, infos = infos,
        contestTabs = mapOf(1 to ContestTabulation(info1, votesNoCvr, ncards=noCvrSize)),
        )
    poolb.adjustCards = poolUnderVotes
    val pool = poolb.build()
    val pools = listOf( pool)

    val expectNc = noCvrSize + cvrSize + Np
    require (expectNc == Nc)

    val cvrNc = votesCvrSum + cvrUndervotes
    require (cvrNc >= votesCvrSum)

    val expectNc3 = pools.sumOf { it.ncards() } + cvrNc + Np
    require (expectNc3 == Nc)

    val contest = Contest(info1, mapOf(0 to winnerVotes, 1 to loserVotes), Nc = Nc, Ncast = Nc - Np)
    info1.metadata["PoolPct"] = (100.0 * poolNcards / Nc).toString()

    val mvrs = makeMvrs(contest, cvrNc, cvrVotes, cvrUndervotes, pool, extraInPool)
    val cardManifest = makeCardManifest2(infos, mvrs, pool)

    // switch to OneAuditPoolFromCvrs; why ? they appear to be identical
    val (oaUA, cardPools) = makeOneAuditTestContests(infos, listOf(contest), listOf(pool), cardManifest, mvrs)

    return ContestMvrCardAndPops(oaUA.first(), mvrs, cardManifest, cardPools.map { it.toOneAuditPool() })
}

// these are the mvr truth
fun makeMvrs(
    contest: Contest,
    cvrNcards: Int,
    cvrVotes:Map<Int, Int>,
    cvrUndervotes: Int,
    pool: CardPoolIF,
    extraInPool: Int,
): List<Cvr> {

    val mvrs = mutableListOf<Cvr>()
    val info = contest.info()

    // add the regular cvrs
    if (cvrNcards > 0) {
        val vunderCvrs = Vunder.fromNpop(contest.id, cvrUndervotes, cvrNcards, cvrVotes, info.voteForN)
        val cvrCvrs =
            makeCvrsForOnePoolV(mapOf(info.id to vunderCvrs), Pair(CardStyle.fromCvrStyle.county, 42), pool.hasExactContests())
        mvrs.addAll(cvrCvrs) // makes a new, independent set of simulated Cvrs with the contest's votes, undervotes, and phantoms.
    }

    // add the pooled cvrs
    pool.possibleContests().forEach { contestId ->
        val vunderPool = pool.votesAndUndervotes(contestId)
        val poolCvrs = makeCvrsForOnePoolV(
            mapOf(info.id to vunderPool),
            poolId = pool.id(),
            pool.hasExactContests()
        )
        require(pool.ncards() == poolCvrs.size)
        mvrs.addAll(poolCvrs)
    }

    // add phantoms
    repeat(contest.Nphantoms()) {
        mvrs.add(Cvr("phantom$it", mapOf(contest.info().id to intArrayOf()), phantom = true))
    }
    require(contest.Nc() == mvrs.size)

    // add the extra cvrs: these are also in the pool, and they cause the margin to be diluted
    val extraContestId = contest.id+1
    repeat(extraInPool) {
        mvrs.add( Cvr("extra$it", mapOf(extraContestId to intArrayOf()), false, poolId=pool.id()))
    }

    mvrs.shuffle()
    return mvrs
}

private fun makeCardManifest2(infos: Map<Int, ContestInfo>, mvrs: List<Cvr>, pool: CardPool): List<AuditableCard> {
    // the union of the first two styles
    val expandedContestIds = infos.keys.toList().toIntArray()
    val expanded = CardStyle(CardStyle.fromCvrStyle.county, "expanded", 42, expandedContestIds, false)

    // make the cards with the expanded card style
    return mvrsToAuditableCardsList(mvrs, listOf(expanded))
}

////////////////////////////////////////////////////////////////////////////////////////////////

fun makeOneAuditTestContests(
    infos: Map<Int, ContestInfo>, // all the contests in the pools
    contestsToAudit: List<Contest>, // the contests you want to audit
    cardStyles: List<StyleIF>,
    cardManifest: List<AuditableCard>,
    mvrs: List<Cvr>, // this must be just for tests
): Pair<List<ContestWithAssertions>, List<OneAuditPoolFromCvrs>> {

    val cards = Closer(cardManifest.iterator())
    val manifestTabs = tabulateAuditableCards(cards, infos)
    val npopMap = manifestTabs.mapValues { it.value.ncardsTabulated }

    // create pools from cardStyles and populate the pool counts from the mvrs
    val poolsFromCvrs = calcOneAuditPoolsFromMvrs(infos, cardStyles, mvrs)

    // create the OneAudit contests
    val contestsUA = makeOneAuditContests(contestsToAudit, npopMap, poolsFromCvrs, hasStyle = false)

    return Pair(contestsUA, poolsFromCvrs)
}

fun calcOneAuditPoolsFromMvrs(
    infos: Map<Int, ContestInfo>,
    populations: List<StyleIF>,
    mvrs: List<Cvr>,
): List<OneAuditPoolFromCvrs> {  // poolId -> CardPoolFromCvrs

    // The styles have the name, poolId, and contest list
    val poolsFromCvrs = populations.map { style ->
        val poolFromCvr = OneAuditPoolFromCvrs(CardStyle.fromCvrStyle.county, style.name(), style.id().second, style.hasExactContests(), infos)
        style.possibleContests().forEach { poolFromCvr.contestTabs[it]  = ContestTabulation( infos[it]!!) }
        poolFromCvr
    }.associateBy { it.poolId }

    // populate the pool counts from the mvrs
    mvrs.filter{ it.poolId != null }.forEach {
        val pool = poolsFromCvrs[it.poolId!!.second]
        if (pool != null) pool.accumulateVotes(it)
    }

    return poolsFromCvrs.values.toList()
}

class CardPoolTest(
    override val poolName: String,
    override val poolId: Int,
    val possibleContests: IntArray,      // the list of possible contests.
    val hasExactContests: Boolean,
    val totalCards: Int,
): CardPoolIF, StyleIF {
    // override fun county() = COUNTY
    override fun name() = poolName
    override fun id() = Pair(CardStyle.fromCvrStyle.county, poolId)
    override fun hasExactContests() = hasExactContests
    override fun ncards() = totalCards
    override fun hasContest(contestId: Int) = possibleContests.contains(contestId)
    override fun possibleContests() = possibleContests

    override fun contestTab(contestId: Int): ContestTabulation? {
        TODO("Not yet implemented")
    }

    override fun votesAndUndervotes(contestId: Int): Vunder {
        TODO("Not yet implemented")
    }
}