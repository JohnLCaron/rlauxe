package org.cryptobiotic.rlauxe.estimate

import org.cryptobiotic.rlauxe.audit.AuditType
import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.util.*
import org.cryptobiotic.rlauxe.audit.StyleIF
import org.cryptobiotic.rlauxe.audit.CardPoolIF
import org.cryptobiotic.rlauxe.audit.CardStyle
import org.cryptobiotic.rlauxe.audit.makeFromVotes
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import kotlin.Int
import kotlin.String
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private const val debugAdjust = false

// (mvrs, cards, pools, styles)
data class MvrCardAndPops(val mvrs: List<AuditableCard>, val cards: List<AuditableCard>, val pools: List<CardPoolIF>, val cardStyles: List<StyleIF>)

// TODO convert to using Vunder, which also models contests missing on a card

/**
 * Creates a set of contests and populations, with randomly chosen candidates and margins.
 * It can create cvrs that reflect the contests' exact votes.
 * TODO Not for OneAudit, use makeOneAuditTest()
 * TODO use Vunder, which also models contests missing on a card
 */
data class MultiContestTestData(
    val ncontest: Int,
    val nballotStyles: Int,
    val totalBallots: Int, // including undervotes and phantoms
    val marginRange: ClosedFloatingPointRange<Double> = 0.01.. 0.03,
    val underVotePctRange: ClosedFloatingPointRange<Double> = 0.01.. 0.30, // needed to set Nc
    val phantomPctRange: ClosedFloatingPointRange<Double> = 0.00..  0.005, // needed to set Nc
    val ncands: Int? = null,
    // val poolPctForTestData: Double? = null,  // if not null, make a pool with this pct with two ballotStyles
    val seqCands: Boolean = false, // if true, use ncands = 2 .. ncontests + 1
    val hasExactContests: Boolean = false, // if true, use ncands = 2 .. ncontests + 1
    val auditType: AuditType = AuditType.CLCA,
) {
    // val poolId = if (poolPctForTestData == null) null else 1
    val ballotStylePartition: Map<Int, Int>

    val contestTestBuilders: List<ContestTestDataBuilder>
    val contests: List<Contest>
    val cardStyles: List<CardStyle>
    var countBallots = 0

    init {
        require(ncontest > 0)
        require(nballotStyles > 0)
        require(totalBallots > nballotStyles * ncontest) // TODO

        ballotStylePartition = partition(totalBallots, nballotStyles).toMap() // Map bsidx -> ncards in each ballot style (bs)
        // ballotStylePartition = if (poolPctForTestData == null) partition(totalBallots, nballotStyles).toMap() // Map bsidx -> ncards in each ballot style (bs)
        //    else partitionWithPool(totalBallots, nballotStyles, poolPctForTestData).toMap()

        // between 2 and 4 candidates, margin is a random number in marginRange
        contestTestBuilders = List(ncontest) { it }.map {// id same as index
            var useNcands = ncands ?: max(Random.nextInt(5), 2)
            if (seqCands) useNcands = it + 2
            ContestTestDataBuilder(it, useNcands,
                marginRange.start + if (marginRange.endInclusive <= marginRange.start) 0.0 else Random.nextDouble(marginRange.endInclusive - marginRange.start),
                underVotePctRange.start + if (underVotePctRange.endInclusive <= underVotePctRange.start) 0.0 else Random.nextDouble(underVotePctRange.endInclusive - underVotePctRange.start),
                phantomPctRange.start + if (phantomPctRange.endInclusive <= phantomPctRange.start) 0.0 else Random.nextDouble(phantomPctRange.endInclusive - phantomPctRange.start),
                // TODO ChoiceFunction ??
            )
        }

        // every contest has between 1 and 4 ballot styles, randomly chosen
        val contestBstyles = mutableMapOf<ContestTestDataBuilder, Set<Int>>() // fcontest -> set(ballot style id)
        contestTestBuilders.forEach{ fcontest ->
            val nbs = min(nballotStyles, 1 + Random.nextInt(4))
            val bset = mutableSetOf<Int>() // the ballot style idx, 0 based
            while (bset.size < nbs) { // randomly choose nbs ballot styles
                bset.add(Random.nextInt(nballotStyles))
            }
            fcontest.ballotStyles = bset
            contestBstyles[fcontest] = bset
        }

        // partition totalBallots amongst the ballotStyles
        cardStyles = List(nballotStyles) { it }.map { idx ->
            var contestsForThisBs = contestBstyles.filter{ (fc, bset) -> bset.contains( idx ) }
                .map { (fc, _) -> fc }

            // every ballot style needs at least one contest. just make it first contest I guess
            if (contestsForThisBs.isEmpty()) contestsForThisBs = listOf(contestTestBuilders.first())
            val contestIds = contestsForThisBs.map { it.info.id }
            val ncards = ballotStylePartition[idx]!!
            countBallots += ncards
            CardStyle(COUNTY, "style$idx", idx, contestIds.toIntArray(), hasExactContests).setNcards(ncards)
        }
        require(countBallots == totalBallots)
        countCards()
        contests = contestTestBuilders.map { it.makeContest() }
    }

    // set contest.ncards
    fun countCards() {
        cardStyles.forEach { bs ->
            bs.possibleContests.forEach { contestId ->
                val contest = contestTestBuilders.find { it.info.id == contestId }!!
                contest.ncards += bs.ncards
            }
        }
    }

    // (mvrs, cards, pools, styles)
    fun makeMvrCardAndPops(): MvrCardAndPops {
        // these are the mvr truth
        val mvrs: List<AuditableCard> = makeCvrsFromContests()

        // the union of the first two styles TODO wtf

        /* expand the two cardStyles
        val expandedContestIds = (cardStyles[0].contests + cardStyles[1].contests).toSet().sorted().toIntArray()
        val expandedCardStyles = listOf(
            cardStyles[0].copy(contests = expandedContestIds),
            cardStyles[1].copy(contests = expandedContestIds),
        ) */

        // convert MVRS to cardWithBatchName
        val cardIter = CvrsToCardStylesIterator(
            type=auditType,
            allCvrs = Closer(mvrs.iterator()),
            styles = cardStyles,
        )

        // cardWithBatchName to AuditableCard
        val cards = mutableListOf<AuditableCard>()
        // val converter: CloseableIterator<AuditableCard> = mergeStylesIntoCards(batchNameIter, styles = cardStyles)
        cardIter.forEach { it ->
            cards.add(it)
        }

        /* we need to populate the pool tab with the votes
        val infos = contests.associate { it.id to it.info() }
        val pool = OneAuditPoolFromCvrs("pool", 1, false, infos)
        expandedContestIds.forEach { id -> pool.contestTabs[id] = ContestTabulation(infos[id]!!) }
        mvrs.forEach { mvr ->
            if (mvr.poolId == 1) pool.accumulateVotes(mvr)
        } */

        //val addStyles = AddStyles(cardStyles)
        //val mvrsWithStyles = mvrs.map{ addStyles(it) }

        return MvrCardAndPops(mvrs, cards, emptyList(), cardStyles)
    }

    override fun toString() = buildString {
        append("ncontest=$ncontest, nballotStyles=$nballotStyles, totalBallots=$totalBallots")
        appendLine(" marginRange=$marginRange underVotePct=$underVotePctRange phantomPct=$phantomPctRange")
        contestTestBuilders.forEach { fcontest ->
            append("  $fcontest")
            val bs4id = cardStyles.filter{ it.hasContest(fcontest.contestId) }.map{ it.name }
            appendLine(" ballotStyles=$bs4id")
        }
        appendLine("")
        cardStyles.forEach { appendLine("  $it") }
    }

    fun makeCvrsFromContests(): List<AuditableCard> {
        contestTestBuilders.forEach { it.resetTracker() } // startFresh
        val cvrbs = CardBuilders().addContests(contestTestBuilders.map { it.info })
        val result = mutableListOf<AuditableCard>()
        cardStyles.forEach { cardStyle ->
            val fcontests = contestTestBuilders.filter { cardStyle.hasContest(it.info.id) }
            repeat(cardStyle.ncards) {
                // add regular Cvrs including undervotes
                result.add( makeCvr(cvrbs, fcontests, poolId = cardStyle.id)) // hijack poolId
            }
        }

        // fun makePhantoms(
        //    county: String,
        //    contests: List<ContestIF>, // use contest.Nphantoms()
        //    startIdx: Int = 0,
        //    prefix: String = "phantom-",
        result.addAll(makePhantoms(COUNTY, contests, startIdx = cvrbs.nextCvrId))
        result.shuffle(Random)
        return result
    }

    private fun makeCvr(cvrbs: CardBuilders, fcontests: List<ContestTestDataBuilder>, poolId: Int?): AuditableCard {
        val cvrb = cvrbs.addCvr()
        fcontests.forEach { fcontest -> fcontest.addContestToCvr(cvrb) }
        return cvrb.build(poolId)
    }

    fun makeCardsFromContests(startCvrId : Int = 0): List<AuditableCard> {
        contestTestBuilders.forEach { it.resetTracker() } // startFresh

        var nextCardId = startCvrId
        val result = mutableListOf<AuditableCard>()
        cardStyles.forEach { cardStyle ->
            val fcontests = contestTestBuilders.filter { cardStyle.hasContest(it.info.id) }
            repeat(cardStyle.ncards) {
                // val poolId = if ((poolPctForTestData != null) && cardStyle.id  < 2) 1 else null
                result.add( makeCard(nextCardId++, fcontests, poolId = cardStyle.id, styleId=cardStyle.id))
            }
        }

        result.addAll(makePhantoms(COUNTY, contests, startIdx = result.size))
        result.shuffle(Random)
        return result
    }

    private fun makeCard(nextCardId: Int, fcontests: List<ContestTestDataBuilder>, poolId: Int?, styleId: Int): AuditableCard {
        val cardBuilder = CardBuilder("card${nextCardId}", COUNTY, "", nextCardId, poolId=poolId, styleId=styleId)
        fcontests.forEach { fcontest -> fcontest.addContestToCard(cardBuilder) }
        return cardBuilder.build()
    }
}

// This creates a multicandidate contest with the two closest candidates having exactly the given margin.
// It can create cvrs that exactly reflect this contest's vote; so can be used in simulating the audit.
// The cvrs are not multicontest.
data class ContestTestDataBuilder(
    val contestId: Int,
    val ncands: Int,
    val margin: Double, // margin of top highest vote getters, not counting undervotePct, phantomPct
    val undervotePct: Double, // needed to set Nc
    val phantomPct: Double, // needed to set Nc
    val choiceFunction: SocialChoiceFunction = SocialChoiceFunction.PLURALITY,
) {
    val candidateNames: List<String> = List(ncands) { it }.map { "cand$it" }
    val info = ContestInfo("contest$contestId", contestId, candidateNames = listToMap(candidateNames), choiceFunction)

    var ballotStyles: Set<Int> = emptySet()
    var ncards = 0 // sum of nvotes and underCount
    var underCount = 0
    var phantomCount = 0
    var adjustedVotes: List<Pair<Int, Int>> = emptyList() // (cand, nvotes) includes undervotes
    var trackVotesRemaining = mutableListOf<Pair<Int, Int>>()
    var votesLeft = 0

    fun resetTracker() {
        trackVotesRemaining = mutableListOf()
        trackVotesRemaining.addAll(adjustedVotes)
        votesLeft = ncards
    }

    fun makeContest(): Contest {
        this.underCount = (this.ncards * undervotePct).toInt()
        this.phantomCount = (this.ncards * phantomPct).toInt()
        val Nc = this.ncards + this.phantomCount

        val nvotes = this.ncards - underCount
        if (nvotes == 0) {
            return Contest(this.info, emptyMap(), Nc, this.ncards)
        }
        val votes: List<Pair<Int, Int>> = partition(nvotes, ncands)
        var svotes = votes.sortedBy { it.second }.reversed().toMutableList()

        // adjust the margin between the first and second highest votes.
        var adjust = 100
        while (abs(adjust) > 2) {
            if (debugAdjust) println("${this.info.name} before=$svotes")
            adjust = adjust(svotes, Nc)
            if (debugAdjust) println("${this.info.name} after=$svotes adjust=$adjust")
            svotes = svotes.sortedBy { it.second }.reversed().toMutableList()
            if (debugAdjust) println()
        }
        val contest = Contest(this.info, svotes.toMap(), Nc, this.ncards)

        svotes.add(Pair(ncands, underCount)) // the adjusted votes include the undervotes TODO check this
        this.adjustedVotes = svotes // includes the undervotes
        return contest
    }

    // maybe adjust doesnt need the undervotes?
    fun adjust(svotes: MutableList<Pair<Int, Int>>, Nc: Int): Int {
        val winner = svotes[0]
        val loser = svotes[1]
        val wantMarginDiff = roundUp(margin * Nc)
        val haveMarginDiff = (winner.second - loser.second)
        val adjust: Int = roundUp((wantMarginDiff - haveMarginDiff) * 0.5) // can be positive or negetive
        svotes[0] = Pair(winner.first, winner.second + adjust)
        svotes[1] = Pair(loser.first, loser.second - adjust)
        return adjust // will be 0 when done
    }

    // choose Candidate, add contest, including undervote
    fun addContestToCard(cvrb: CardBuilder) {
        val candidateIdx = chooseCandidate(Random.nextInt(votesLeft))
        if (candidateIdx == ncands) {
            cvrb.replaceContestVote(info.id, null) // undervote
        } else {
            cvrb.replaceContestVote(info.id, info.candidateIds[candidateIdx])
        }
    }

    // choose Candidate, add contest, including undervote
    fun addContestToCvr(cvrb: CardBuilder2) {
        val candidateIdx = chooseCandidate(Random.nextInt(votesLeft))
        if (candidateIdx == ncands) {
            cvrb.addContest(info.name) // undervote
        } else {
            cvrb.addContest(info.name, info.candidateIds[candidateIdx])
        }
    }

    // choice is a number from 0..votesLeft
    // shrink the partition as votes are taken from it
    fun chooseCandidate(choice: Int): Int {
        var sum = 0
        var nvotes = 0
        var idx = 0
        while (idx <= ncands) {
            nvotes = trackVotesRemaining[idx].second
            sum += nvotes
            if (choice < sum) break
            idx++
        }
        val candidateIdx = trackVotesRemaining[idx].first
        require(nvotes > 0)
        trackVotesRemaining[idx] = Pair(candidateIdx, nvotes - 1)
        votesLeft--

        val checkVoteCount = trackVotesRemaining.sumOf { it.second }
        require(checkVoteCount == votesLeft)
        return candidateIdx
    }

    override fun toString() = buildString {
        append("ContestTestData($contestId, ncands=$ncands, margin=${df(margin)}, $choiceFunction ncards=$ncards ballotStyles=$ballotStyles")
    }
}

// partition nthings into npartitions randomly
// return map partitionIdx -> nthings in the partition, where sum(nthings in the partition) = nthings
// NOTE partitionIdx not id!!
fun partition(nthings: Int, npartitions: Int): List<Pair<Int, Int>> {
    val cutoffs = List(npartitions - 1) { it }.map { Pair(it, Random.nextInt(nthings)) }.toMutableList()
    cutoffs.add(Pair(npartitions - 1, nthings)) // add the end point

    // put in order
    val sortedCutoffs = cutoffs.sortedBy { it.second }

    // turn that into a partition
    var last = 0
    val partition = mutableListOf<Pair<Int, Int>>()
    sortedCutoffs.forEach { ps ->
        partition.add(Pair(ps.first, ps.second - last))
        last = ps.second
    }
    return partition
}

fun partitionWithPool(nthings: Int, npartitions: Int, poolPct: Double): List<Pair<Int, Int>> {
    val poolSize = roundToClosest(nthings * poolPct)
    val thingsLeft = nthings - poolSize
    val partitionsLeft = npartitions - 2

    val cutpoints = List(partitionsLeft - 1) { it }.map { Pair(2 + it, poolSize + Random.nextInt(thingsLeft)) }.toMutableList()
    cutpoints.add(Pair(partitionsLeft + 1, nthings)) // add the end point

    // put the two pool partition in front, then get a list sorted by cutpoint
    val sortedCutoffs =  cutpoints.sortedBy { it.second }
    val allCutoffs = listOf(Pair(0, poolSize/2), Pair(1, poolSize)) + sortedCutoffs

    // turn that into a partition, a list partitionIdx -> nthings in the partition
    var last = 0
    val partition = mutableListOf<Pair<Int, Int>>()
    allCutoffs.forEach { ps ->
        partition.add(Pair(ps.first, ps.second - last))
        last = ps.second
    }
    return partition
}

class CvrsToCardStylesIterator(
    val type: AuditType,
    val allCvrs: CloseableIterator<AuditableCard>,
    styles: List<StyleIF>?,  //  either CardPool or CardStyle
): CloseableIterator<AuditableCard> {

    val styleMap = styles?.associateBy{ it.contestIdSet() } ?: emptyMap()
    var cardIndex = 0 // 0 based index

    override fun hasNext() = allCvrs.hasNext()

    override fun next(): AuditableCard {
        val org = allCvrs.next()
        val style = styleMap[org.contestIds.toSet()]
        val hasCvr = type.isClca() || (type.isOA() && org.poolId == null)
        val votes = if (hasCvr) org.votes()!! else null  // removes votes for pooled data

        val styleId = when {
            (style != null) -> style.id()
            org.phantom() -> CardStyle.phantomStyle.id()
            else -> CardStyle.fromCvrStyle.id()
        }
        val (contestIds, contestStarts, candidates) = makeFromVotes(votes)
        val cardm = AuditableCard(
            id = org.id,
            county = COUNTY,
            location = "",
            index = cardIndex++,
            prn = 0,
            phantom=org.phantom,
            styleId = styleId.second,
            contestIds = contestIds,
            contestStarts = contestStarts,
            candidates = candidates,
            poolId = if (type.isClca()) null else org.poolId,
        )
        if (style != null) cardm.setStyle(style)
        return cardm
    }

    override fun close() = allCvrs.close()
}

// TODO replace with Cards
class CardBuilders(startCvrId: Int = 0) {
    val builders = mutableListOf<CardBuilder2>()
    var COUNTY = startCvrId
    val contests = mutableMapOf<String, ContestBuilder>()
    var contestId = 0
    var nextCvrId = 1

    // possible contests
    fun addContests(rcontests: List<ContestInfo>): CardBuilders {
        rcontests.forEach {
            val c = ContestBuilder(it.name, it.id)
            c.candidates.putAll(it.candidateNames)
            contests[it.name] = c
        }
        return this
    }

    fun getContest(contestName: String): ContestBuilder {
        return contests.getOrPut(contestName) { ContestBuilder( contestName, contestId++) }
    }

    fun getContest(contestId: Int): ContestBuilder? {
        return contests.values.find { it.id == contestId }
    }

    // add a new CvrBuilder
    fun addCvr(poolId: Pair<String, Int>? = null): CardBuilder2 {
        this.nextCvrId++
        val cb = CardBuilder2(this, "card${nextCvrId}", poolId = poolId)
        builders.add(cb)
        return cb
    }

    fun addPhantomCvr(cvrId: String? = null): CardBuilder2 {
        val useId = cvrId?: "card${this.nextCvrId++}"
        val cb = CardBuilder2(this, useId, phantom=true)
        builders.add(cb)
        return cb
    }

    fun addCvr(cvrId: String, poolId: Pair<String, Int>?): CardBuilder2 {
        val cb = CardBuilder2(this, cvrId, poolId = poolId)
        builders.add(cb)
        return cb
    }

    fun build(): List<AuditableCard> {
        return builders.map { it.build() }
    }

    /*
    companion object {
        fun convertCvrsToBuilders(contests:List<ContestInfo>, cvrs: List<AuditableCard>): List<CardBuilder2> {
            val cvrsbs = CardBuilders()
            cvrsbs.addContests( contests)
            cvrs.forEach { CardBuilder2.fromCvr(cvrsbs, it) }
            return cvrsbs.builders
        }
    } */
}

// builds one card
class CardBuilder2(
    val builders: CardBuilders,
    val id: String,
    val phantom: Boolean = false,
    val poolId: Pair<String, Int>? = null,
) {
    val contests = mutableMapOf<Int, ContestVoteBuilder>() // contestId -> ContestVoteBuilder

    fun addContest(contestName: String): ContestVoteBuilder {
        val contest = builders.getContest(contestName)
        return contests.getOrPut(contest.id) { ContestVoteBuilder(this, contest) }
    }

    fun addContest(contestName: String, candidateId: Int?): ContestVoteBuilder {
        val contest = builders.getContest(contestName)
        val cb = contests.getOrPut(contest.id) { ContestVoteBuilder(this, contest) }
        if (candidateId != null) {
            cb.addCandidate(candidateId)
        }
        return cb
    }

    fun addContest(contestName: String, candidateName: String?): ContestVoteBuilder {
        val contest = builders.getContest(contestName)
        val cb = contests.getOrPut(contest.id) { ContestVoteBuilder(this, contest) }
        if (candidateName != null) {
            cb.addCandidate(candidateName)
        }
        return cb
    }

    fun addContest(contestId: Int, votes: IntArray): CardBuilder2  {
        val contest: ContestBuilder? = builders.getContest(contestId)
        // if contest not present, just skip
        if (contest != null) {
            val cvb: ContestVoteBuilder = contests.getOrPut(contest.id) { ContestVoteBuilder(this, contest) }
            votes.forEach { cvb.votes.add(it) }
        }
        return this
    }

    fun done() = builders

    fun build(usePoolId: Int?=null) : AuditableCard {
        val votes: Map<Int, IntArray> = contests.values.map { it.build() }.toMap()
        //         fun fromCvr(id: String, votes: Map<Int, IntArray>, poolId:Int?=null, phantom: Boolean = false): AuditableCard {
        //            return fromVotes(id, "", "", 0, 0, phantom, styleId = CardStyle.fromCvrStyle.id,
        //                votes=votes, poolId=poolId, )
        //        }
        return AuditableCard.fromCvr(id, votes, poolId = usePoolId?: this.poolId?.second, phantom = phantom, )
    }

    /*
    companion object {
        fun fromCvr(builders: CvrBuilders, cvr: Cvr): CvrBuilder {
            val cvrb: CvrBuilder = if (cvr.phantom) builders.addPhantomCvr(cvr.id) else builders.addCvr(cvr.id, cvr.poolId)
            cvr.votes.forEach { contestId, votes ->
                cvrb.addContest(contestId, votes)
            }
            return cvrb
        }
    } */
}

class ContestBuilder(val name: String, val id: Int) {
    val candidates = mutableMapOf<String, Int>()
    var candidateId = 0

    val candidateIds: List<Int> by lazy { candidates.values.toList() }

    fun getCandidateIdx(name: String): Int {
        return candidates.getOrPut(name) { candidateId++ }
    }
}

class ContestVoteBuilder(
    val builder: CardBuilder2,
    val contest: ContestBuilder,
) {
    val votes = mutableListOf<Int>() // List(candidateId))

    fun addCandidate(candName: String, addVote: Int = 1): ContestVoteBuilder {
        val candIdx =  contest.getCandidateIdx(candName)
        if (addVote == 1) votes.add(candIdx)
        return this
    }

    fun addCandidate(candId: Int, addVote: Int = 1): ContestVoteBuilder {
        if (addVote == 1) votes.add(candId) // assumes vote = 1, only need track the candidates who got one vote
        return this
    }

    fun build(): Pair<Int, IntArray> {
        return Pair(contest.id, votes.toIntArray())
    }

    fun done() = builder
    fun ddone() = builder.builders
}