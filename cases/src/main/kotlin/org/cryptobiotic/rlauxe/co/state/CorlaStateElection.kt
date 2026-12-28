package org.cryptobiotic.rlauxe.co.state

import com.github.michaelbull.result.unwrap
import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.co.simulate.EstCountyStyleNcards
import org.cryptobiotic.rlauxe.co.county.*
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.county.writeCountyContestData
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.bin.writeFastSamplingCards
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.CardHeader
import org.cryptobiotic.rlauxe.persist.csv.ManifestCardHeader
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.csv.readManifestCards
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsv
import org.cryptobiotic.rlauxe.persist.csv.writeManifestCardCsv
import org.cryptobiotic.rlauxe.persist.protobuf.writeProtoCards
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.persist.validateOutputDirOfFile
import org.cryptobiotic.rlauxe.strata.writeStrataData
import org.cryptobiotic.rlauxe.util.*
import org.cryptobiotic.rlauxe.workflow.*

import java.io.FileOutputStream
import java.io.OutputStreamWriter
import kotlin.collections.forEach
import kotlin.collections.map
import kotlin.io.path.Path
import kotlin.io.path.deleteIfExists
import kotlin.random.Random

private val logger = KotlinLogging.logger("CorlaStateElection")

// A Corla state election with CVRS. Builds on the CountyElection, which have already been written.
// We want to be able to update the county elections individually, then run this again to recreate the state election
class CorlaStateElection(
    val topdir: String,
    val stateInput: ElectionInput,
    val mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    val errorRate: Double? = null,
    variantEnum: ElectionVariantEnum,
): ElectionBuilder {
    val everyNth = if (errorRate != null) roundUp(1.0 / errorRate) else 0
    val random = Random.Default

    val variant = ElectionVariant(variantEnum)
    val electionName = stateInput.javaClass.simpleName

    val statePools = mutableListOf<CardPool>()
    val stateStyles = mutableListOf<StyleIF>()
    val stateStyleMap: Map<Pair<String, Int>, StyleIF>
    val countyAcPools = mutableListOf<CountyTabulation>()

    // val countyCvrPools = mutableListOf<CountyPools>()
    val vunderPoolMap: Map<Pair<String, Int>, VunderPool>
    val countyPops = mutableMapOf<String, MutableMap<Int, Int>>() // county -> contest -> population

    val contestsUA: List<ContestWithAssertions>
    val contestCandIds: Map<Int, IntArray> // contestId -> list of candidate Ids
    val ncards: Int

    init {
        // write the card manifest here, then generate mvrs against it
        // TODO put inside a use clause ??
        val publisher = Publisher(topdir)
        validateOutputDirOfFile(publisher.cardManifestFile())
        val cardManifestWriter: OutputStreamWriter = FileOutputStream(publisher.cardManifestFile()).writer()
        cardManifestWriter.write(CardHeader)
        val manifestCardWriter: OutputStreamWriter = FileOutputStream(publisher.manifestCardFile()).writer()
        manifestCardWriter.write(ManifestCardHeader)

        val stateContests = mutableMapOf<Int, MutableList<Pair<String, Contest>>>() // contestId -> countyName, countyContest

        var totalCvrCardCount = 0
        var stateStyleId = 1

        var countyPoolsId = 1
        var stateCardIndex = 1

        for (countyName in stateInput.counties()) {
            println(countyName)
            val countyDir = "$topdir/county/$countyName"
            val result = AuditRecord.readPartialResult(countyDir)
            if (result.isErr) {
                logger.error { "$countyName got error ${result}" }
                continue
            }
            val countyAuditRecord = result.unwrap()

            // the county cards reference the county pool and style Ids....
            val modifiedCountyStyles = mutableListOf<StyleIF>()
            val countyStyleIdMap = mutableMapOf<Int, Int>()
            val countyCardPools = countyAuditRecord.readCardPools()
            if (countyCardPools != null) {
                val poolsModified = countyCardPools.map { cardPool ->
                    val nextStyleId = stateStyleId++
                    countyStyleIdMap[cardPool.id] = nextStyleId
                    cardPool.copy(id=nextStyleId) // global style id
                }
                statePools.addAll(poolsModified)
                modifiedCountyStyles.addAll(poolsModified)
            }

            val countyStyles = countyAuditRecord.readCardStyles2()
            val stylesModified = countyStyles.map { cardStyleIF ->
                val cardStyle = cardStyleIF as CardStyle
                val nextStyleId = stateStyleId++
                countyStyleIdMap[cardStyle.id] = nextStyleId
                cardStyle.copy(id=nextStyleId) // global style id
            }
            stateStyles.addAll(stylesModified)
            modifiedCountyStyles.addAll(stylesModified)

            // read county cvrs (already canonicalized) and write out unsorted card manifest
            // not adding the styles, but existing style and pools ids are correct
            // need to add styles to tabulate ??
            // TODO existing style and pools ids are no longer correct, as they must be merged into unique ids....
            //   problem is that the cards reference the local county ids.

            // convenient to count population here; pools can make pop > ncards
            val countyPop = mutableMapOf<Int, Int>() // contestId -> ncards
            countyPops[countyName] = countyPop
            val countyPublisher = Publisher(countyDir)

            val countyStyleMap = countyStyles.associateBy { it.id }
            val countyCardsIter = readCardsCsvIterator(countyPublisher.cardManifestFile()) { org ->
                if (countyStyleMap[org.styleId] == null)
                    logger.error { "cant find ${org.styleId} in countyStyleMap" }
                val style = countyStyleMap[org.styleId]!!
                style.possibleContests().forEach { contestId ->
                    val accum = countyPop.getOrDefault(contestId, 0)
                    countyPop[contestId] = accum + 1
                }

                // reindex and assign global styleId
                org.copy(index = stateCardIndex++, styleId = countyStyleIdMap[org.styleId]!!)
            }

            val countyManifestCards = readManifestCards(countyPublisher.manifestCardFile()) { org ->
                if (countyStyleMap[org.styleId] == null)
                    logger.error { "cant find ${org.styleId} in countyStyleMap" }
                val style = countyStyleMap[org.styleId]!!
                style.possibleContests().forEach { contestId ->
                    val accum = countyPop.getOrDefault(contestId, 0)
                    countyPop[contestId] = accum + 1
                }

                // reindex and assign global styleId
                // org.copy(index = stateCardIndex++, styleId = countyStyleIdMap[org.styleId]!!)
                org.copy(styleId = countyStyleIdMap[org.styleId]!!)
            }

            // append county cards to the cardManifest
            var countyCardCount = 0
            countyCardsIter.use { cardIter ->
                while (cardIter.hasNext()) {
                    cardManifestWriter.write(writeCardCsv(cardIter.next()))
                    countyCardCount++
                }
            }
            totalCvrCardCount += countyCardCount

            countyManifestCards.use { cardIter ->
                while (cardIter.hasNext()) {
                    manifestCardWriter.write(writeManifestCardCsv(cardIter.next()))
                }
            }

            // these are the auditcenter tabs
            val countyContestTabs = mutableMapOf<Int, ContestTabulation>()
            countyAuditRecord.contests.map { it.contest as Contest }.forEach { contest ->
                val contestList = stateContests.getOrPut(contest.id) { mutableListOf() }
                contestList.add(Pair(countyName, contest))
                countyContestTabs.sumContestTabulationsFromCandVotes(contest.info, contest.votes, contest.Ncast)
            }

            // used in viewer CountyPoolsTable
            countyAcPools.add(
                CountyTabulation(
                    countyName = countyName,
                    countyPoolsId = countyPoolsId++,
                    contestTabs = countyContestTabs,
                    cardCount = countyCardCount,
                    styles = modifiedCountyStyles,
                )
            )
        } // end loop over counties
        cardManifestWriter.close()
        manifestCardWriter.close()

        val contests = stateContests.map { (contestId, countyList) ->
            var Ncast = 0
            val counties = mutableListOf<String>()

            // heres where we set the statewide contests to the sum of the county contests
            // may not be the reported vote; eg Baca is missing.
            // however, we used the reported vote to create a missing pool; I think those will be the same.
            // TODO track down where they differ ....

            val info = countyList.first().second.info // all infos are identical
            if (info.name.startsWith("Springfield"))
                print("Springfield has id ${info.id} expect 472")

            val voteTabulation = ContestTabulation(info)
            countyList.forEach { (countyName, contest) ->
                Ncast += contest.Ncast // TODO I dont think this is believable for NoCvrs
                counties.add(countyName)
                contest.votes.forEach { (cand, vote) -> voteTabulation.addVote(cand, vote) }
            }
            info.metadata["CvrCounties"] = counties.toList().toString() // could be different than CorlaCounties from countyTabs ??
            /* if (variant.isOA()) {
                val poolTotalCards = allPools.filter { it.hasContest(info.id) }.sumOf { it.ncards() }
                info.metadata["PoolPct"] = if (Nc == 0) "0" else (100.0 * poolTotalCards / Nc).toInt().toString()
            }
            if (variant.phantoms) {
                val phantomsForContest = statePhantoms[info.id] ?: 0
                info.metadata["PhantomPct"] = if (Nc == 0) "" else (100.0 * phantomsForContest / Nc).toInt().toString()
            } */
            // Nc should be from auditcenter, mcontest.nc = round.contestBallotCardCount
            var Nc = stateInput.contestNc[info.name]!!
            if (countyList.size == 1) {
                Ncast = Nc
            }

            if (Ncast > Nc) { // why is Ncast > Nc ?? For 2020, Nc = CorlaNc doesnt include Gunnison votes.
                // val hasGunnison = counties.contains("Gunnison")
                // off by one error somewhere
                if (Ncast > Nc+1) logger.warn{"${info.name} (${info.id}): Ncast $Ncast > $Nc Nc; set Nc= Ncast;"}
                // should actually be Ncast = Nc, but only if you exclude Gunnison
                Nc = Ncast
            }
            Contest(info, voteTabulation.votes, Nc, Ncast) // phantoms = Nc - Ncast
        }

        // sum over counties
        // TODO IRV need Irv tabs
        val npopMap = tabulateNpops(countyPops)
        val c472= npopMap[472]

        contestsUA = makeContestWAs(contests, npopMap, emptyMap(), statePools, variant)

        // stick all the phantoms at the end? or put them by county ??
        // if (variant.phantoms) println("phantomsByContest = ${statePhantoms}")
        require(totalCvrCardCount == stateCardIndex - 1)
        this.ncards = totalCvrCardCount // or totalPoolCardCount? */

        stateStyleMap = stateStyles.associate { it.countyId() to it }
        // this can only be used once, else must be reinitialized....
        vunderPoolMap = statePools.map { cardPool ->
            val vunders = cardPool.possibleContests().associate { Pair(it, cardPool.votesAndUndervotes(it)) }.toMap()
            VunderPool(vunders, cardPool.countyId(), cardPool.hasExactContests)
        }.associateBy { it.poolId }

        contestCandIds = contestsUA.associate { it.id to it.contest.info().candidateIds.toIntArray() }
    }

    override fun electionInfo() =
        ElectionInfo(electionName, variant.auditType, ncards(), contestsUA.size, true, mvrSource = mvrSource)

    override fun contestsUA() = contestsUA
    override fun cardStyles() = stateStyles
    override fun cardPools() = statePools

    override fun countyAcPools(): List<CountyTabulation> = countyAcPools // used by viewer

    // these are the mvrs, we need to simulate the cvrs when they dont exist...
    override fun unsortedMvrsInternal() = null
    override fun unsortedMvrsExternal() = null

    // convert card to mvr on the fly. 0.0011 error rate, randomly change the choice.
    override fun cardToMvrTransformer(): ((AuditableCard) -> AuditableCard) {
        return { card ->
            if (!card.inPool()) {
                if (errorRate != null) flipChoices(card) else card
            } else {
                val style = stateStyleMap[card.styleId()]!!
                card.setStyle(style)
                val vunderPool = vunderPoolMap[card.styleId()]!! // the poolId should match a VunderPool
                vunderPool.simulatePooledCard(card)
            }
        }
    }

    override fun cards() = null // removeVotesFromMvrs(unsortedMvrsExternal(), variant)
    override fun ncards() = ncards

    // seems kind of drastic, every single contest in every cvr
    fun flipChoices(org: AuditableCard): AuditableCard {
        var changed = false
        val votes = org.contestIds.map { id ->
            val candIds = contestCandIds[id]!!
            // I think if there are multiple winners, we just change to a single winner, and so get an error (?).
            if (candIds.size > 1 && random.nextInt(everyNth) == 0) {
                changed = true
                val choiceIdx = random.nextInt(candIds.size) // the index of the random choice
                var newVotes = intArrayOf(candIds[choiceIdx]) // the cand id of the new choice
                if (newVotes.contentEquals(org.votes(id)!!)) newVotes = intArrayOf() // if equals old vote, change to undervote
                Pair(id, newVotes)
            } else {
                Pair(id, org.votes(id)!!)
            }
        }
        return if (!changed) org else org.replaceVotes(votes.toMap())
    }
}


fun AuditableCard.replaceVotes(replaceVotes: Map<Int, IntArray>): AuditableCard {
    val (contestIds, contestStarts, candidates) = makeFromVotes(replaceVotes)
    return this.copy(contestIds=contestIds, contestStarts=contestStarts, candidates=candidates)
}

fun makeCountyElections(
    topdir: String,
    stateInput: ElectionInput,
    mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    variantEnum: ElectionVariantEnum,
) {
    val estCountyCards = EstCountyStyleNcards(stateInput) // for simulation (not used yet)
    val contestInfoBuilder = CorlaStateContestInfoBuilder(stateInput)
    stateInput.counties().forEach { countyName ->
        val countyDir = "$topdir/county/$countyName"
        val countyInput = stateInput.countyInput(countyName)
        requireNotNull(countyInput)
        Logging.addFileAppender("countyName", "$countyDir/logs.log")

        val countyElection = if (countyInput.hasCvrs()) {
            CorlaCountyElection(countyInput, stateInput, contestInfoBuilder, mvrSource, variantEnum)
        } else {
            logger.info { "county $countyName doesnt have cvrs"}
            if (variantEnum == ElectionVariantEnum.Sim) { // TODO test
                val countyAcTabs = stateInput.countyTabsAllContests()[countyName]!!
                val converter = CountyTabsConverter(countyName, countyAcTabs, stateInput, contestInfoBuilder.infosByName)
                val styles = estCountyCards.forCounty(countyName, converter, countyInput.countyPopulation())

                val contestNCards = mutableMapOf<Int, Int>()
                styles.forEach { style ->
                    style.possibleContests.forEach { id ->
                        val contestCount = contestNCards.getOrDefault(id, 0)
                        contestNCards[id] = contestCount + style.ncards()
                    }
                }
                CorlaCountyElectionSimCvrs(countyInput, stateInput, contestInfoBuilder, mvrSource, contestNCards, styles)
            } else
                CorlaCountyElectionNoCvrs(countyInput, stateInput, contestInfoBuilder, mvrSource)
        }
        createElectionRecord(countyElection, topdir = countyDir)
        val countyPublisher = Publisher(countyDir)
        val styles = countyElection.cardStyles()

        //  write protobuf version of the unsorted manifest, for faster reading of county card manifest
        val csvIter1 = readCardsCsvIterator(countyPublisher.cardManifestFile(), AddStyles(styles))
        writeProtoCards(csvIter1, countyPublisher.unsortedCardsProtoFile())

        //  write fastCards with the unsorted manifest, for use in estimating county sample sizes
        val csvIter2 = readCardsCsvIterator(countyPublisher.cardManifestFile(), AddStyles(styles))
        writeFastSamplingCards(csvIter2, styles, countyPublisher.fastSamplingFile())
    }
}

////////////////////////////////////////////////////////////////////
// variant.Sim: CLCA with simulated cvrs for elections without CVRs
// variant.Styles: OneAudit with redacted cards in a multiple pools by style
// variant.OnePool: OneAudit with redacted cards in a single pool
// variant.Phantoms: OneAudit with redacted cards set to isPhantom

fun createCorlaStateElection(
    topdir: String,
    stateInput: ElectionInput,
    creation: AuditCreationConfig,
    roundConfig: AuditRoundConfig,
    mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    variant: ElectionVariantEnum,
    alreadyMadeCounties: Boolean = false,
    startFirstRound: Boolean = true,
 ) {
    val stopwatch = Stopwatch()

    // delete previous logs (or rotate old one?)
    if (!alreadyMadeCounties) Path("$topdir/logs.log").deleteIfExists()
    Logging.addFileAppender("cases", "$topdir/logs.log")
    logger.info {"-------------- createCorlaStateElection for ${stateInput.name()} in $topdir"}

    validateOutputDir(Path(topdir))
    if (!alreadyMadeCounties) {
        // clearDirectory(Path(topdir))
        makeCountyElections(topdir, stateInput, mvrSource = mvrSource, variant)
    }

    val errorRate = roundConfig.simulation.errorRate
    val election = CorlaStateElection(topdir, stateInput, mvrSource = mvrSource, errorRate, variant)

    createElectionRecord(election, topdir = topdir)

    val config = Config(election.electionInfo(), creation, roundConfig)
    createAuditRecord(config, election, topdir = topdir, externalSortDir = topdir, fastSampling = true)

    writeStrataData(topdir, stateInput.countyStrataMap.values.toList())
    val contestMap = election.contestsUA.associate { it.contest.info().name to it }
    val count = writeCountyContestData(topdir, contestMap, stateInput, election.countyPops)
    logger.info{"wrote ${count}  countyContestData"}

    if (startFirstRound) {
        val result = startFirstRound(topdir)
        if (result.isErr) logger.error { result.toString() }
    }

    logger.info{"createCorlaCountyElection took $stopwatch"}
}

/*
auditrecord/
    round1/ (runAudit)
        samplePrns1.json        prns chosen for round1
        sampleMvrs1.csv         mvrs chosen for round1
    cardManifest.csv            card manifest for state                             2.7 G
    sortedCards.csv             card manifest sorted by PRN (createAudit)           2.8 G
    ...
county/                                                                              .855 G
    countyName/
        auditrecord/
            cardManifest.csv    card manifest for county; no prn or poolId, redacted have style no votes
           ...
cvrs/                                                                               1.1G (100 M zipped)
    countyName-Redacted.csv     original cvr file from county
    countyName-Report.txt
    ...
private/                                                                            3.7 G
    sortedMvrs.csv              all mvrs, sorted by PRN (createAudit)               2.8 G
sortChunks/                                                                         2.8 G
    sorted-cards-part-k.csv
countyContestData.csv
countyData.csv
fastSampling.bin                fastest for what-if sampling (createAudit)           .141 G
logs.logs
sortedCards.proto               faster to read (createAudit)                        2.6 G

 */

/*
County contest
|           field |                       value |                                                                         description |
| --------------- | --------------------------- | ----------------------------------------------------------------------------------- |
|          target |                             |                                                         is a Corla targeted contest |
|       NCounties |                     El Paso |                                  number of counties, or the county name if only one |
|              id |                         546 |                                                                  contest identifier |
|            name | State Senator - District 10 |                                                                        contest name |
|          margin |         0.17389678384442783 |                                   voteMargin / population size (smallest assertion) |
|     corlaStrata |                      382583 |                         Corla strata size (from contestRoundFile ballot_card_count) |
|      population |                       88174 |                                                     Nc (hasStyle) or Npop (noStyle) |
|              nc |                       88174 |                                      trusted upper bound on contest number of cards |
|    corlaEstMvrs |                          -1 |            Corla estimated nmvrs (from contestRoundFile estimated_samples_to_audit) |
|   corlaHaveMvrs |                        1195 | single county: count mvrs in county (from comparison file), else min rate algorithm |
|       corlaRisk |       7.276349262910895E-11 |                                                        estimated Corla uniform risk |
| corlaVoteMargin |                       15345 |                            Corla margin in votes (from contestRoundFile min_margin) |
|      voteMargin |                       15345 |                                           (winner-loser) votes (smallest assertion) |
|        haveMvrs |                         222 |                                   number of mvrs that were sampled for this contest |
|         estMvrs |                          37 |                                                     estimated number of mvrs needed |
|      estNewMvrs |                         165 |                                                        estimated new samples needed |
|         estRisk |        3.429879037949587E-9 |                                                                      estimated risk |
Contest 'State Senator - District 10' (546) PLURALITY voteForN=1 votes={0=47416, 1=32071, 2=4613} undervotes=4068, winners=[0] Nc=88174 Nphantoms=6 Nu=4068 sumVotes=84100 Npop=88242 hasStyle=true
   minAssertion= 0/1 votes=47416/32071 diff=15345 dilutedMargin=0.173897 noerror=0.5476

   0 'Larry G. Liston': votes=47416 (56.38%)  (winner)
   1 'Randi McCallian': votes=32071 (38.13%)
   2 'Heather Johnson': votes=4613 (5.49%)
    Total=84100
Metadata
  CORLAhaveMvrs=1195
  CORLAstrataNcards=382583
  CORLAballotCardCount=382583
  CORLAcontestBallotCardCount=88174
  CORLAauditReason=opportunistic_benefits
  CORLAmarginInVotes=15345
  CanonicalCounties=[El Paso]
  CORLAestMvrs=167
  CORLAcountyMvrs=285
  CORLAstatewideNmvrs=0
  CvrCounties=[El Paso]
 */