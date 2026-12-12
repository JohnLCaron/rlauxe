package org.cryptobiotic.rlauxe.corla

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.*
import org.cryptobiotic.rlauxe.auditcenter.CountyStylesFromMvrs
import org.cryptobiotic.rlauxe.auditcenter.CountyTabAllContests
import org.cryptobiotic.rlauxe.auditcenter.MvrStyle
import org.cryptobiotic.rlauxe.co.auditcenter.TabulateCounty
import org.cryptobiotic.rlauxe.co.simulate.CountyPoolsSimCvrs
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.corlaInput.writeCountyContestData
import org.cryptobiotic.rlauxe.estimate.CreateCardsForCountyPools
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.clearDirectory
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsvFile
import org.cryptobiotic.rlauxe.persist.validateOutputDir
import org.cryptobiotic.rlauxe.strata.writeStrataData
import org.cryptobiotic.rlauxe.util.*
import kotlin.Int
import kotlin.String
import kotlin.io.path.Path

// revived

private val logger = KotlinLogging.logger("CountyElectionSim")

// A Corla state election with simulated CVRS. Creates a CountyAuditRecord.
// We want to synthesis cvrs and use them as the cvrPools, using CountyPoolsSimCvrs.
open class CountyElectionSim (
    val statewideInput: StatewideInput,
    val topdir: String,
    val hasStyle: Boolean,
    val name: String,
    val onlyCounty: String? = null,
    val onlyContest: String? = null,
): ElectionBuilder {
    val publisher = Publisher(topdir)
    val ncards: Int
    val contestsUA: List<ContestWithAssertions>
    val countyPools: List<CountyPools>
    val allStyles = mutableListOf<StyleIF>() // both countyPools and cvrPools

    val cvrPools = mutableListOf<CountyPools>()

    init {
        // contests made from auditcenter
        val contestInfos = CorlaStateContestInfoBuilder(statewideInput)

        // countyTabsAllContests(): Map<String, Map<String, TabulateCounty>> // county -> contest -> TabulateCounty
        val contestTabByCounty: Map<String, Map<String, TabulateCounty>> = if (onlyCounty == null)
            statewideInput.countyTabsAllContests().filter { !statewideInput.skipCounties(it.key) }
        else
            mapOf(onlyCounty to statewideInput.countyTabsAllContests()[onlyCounty]!!)

        // make the pools from the auditcenter

        // class CountyPoolsSimCvrs(
        //    infos: List<ContestInfo>,
        //    val contestNcs: Map<String, Int>,
        //    val countiesTabs: Map<String, CountyTabAllContests2>, // county -> CountyTabAllContests2
        //    val contestsTabs: Map<String, ContestTabAllCounties>, // contest name -> CountyTabAllContests2
        //    val mvrStylesMap: Map<String, List<MvrStyle>>, // // county -> List<MvrStyle2>
        //    val choiceMapper: (String) -> String,
        val countyPoolsSimCvrs = CountyPoolsSimCvrs(
            contestInfos.infosByName,
            statewideInput.contestNc,
            statewideInput.countyPopulation(),
            contestTabByCounty,
            statewideInput.contestTabsAllCounties(),
            statewideInput.cardComparison().stylesByCounty.associate { it.countyName to it.styles.values.toList() },
            { countyName, contestName, choiceName -> statewideInput.matchCanonicalCandidate(countyName, contestName, choiceName) },
            onlyContest,
        )

        val countyPoolBuilders: List<CountyPoolsSimCvrs.CountyPoolsBuilder> = countyPoolsSimCvrs.countyPools
        countyPools = countyPoolBuilders.map { it.build() }
        countyPools.forEach {
            allStyles.addAll ( it.styles)
        }
        val lastStyleId = allStyles.maxOf { it.id() }

        // synthesize the cvrs; these have auditcenter styles
        ncards = createAndSaveUnsortedMvrs(countyPools, publisher)

        // read back one county at a time, create the CvrCountyPools and recalc their styles
        var cvrCardCount = 0
        val countyIterator = ReadCountyPools(countyPools, publisher, contestInfos.infos, lastStyleId+11)  // TODO +11 ??
        countyIterator.forEach { cvrPool: CountyPools ->
            cvrCardCount += cvrPool.cardCount
            allStyles.addAll ( cvrPool.styles)
            cvrPools.add(cvrPool)
        }
        val totalCvrTabs = countyIterator.totalCvrTabs
        // val ncast: Map<Int, Int>  = totalCvrTabs.mapValues { it.value.ncards() }
        // just leave it as Ncast = Nc, then the diff goes into the undervote

        // this is building the contests from infos
        val contests = contestBuilder.contests(emptyMap<Int, Int>())

        // where do we get these? difference between the cvr card counts and the contest.Nc = round.contestBallotCardCount
        // can put them is a seperate pool as long as you include them in the unsorted iterator
        // val phantoms = makePhantomCards(contests, 0) // TODO

        // use Nc as Npop TODO wtf?
        contestsUA = contests.map {
            val contestCvrTab = totalCvrTabs[it.id]
            if (contestCvrTab != null) {
                it.info().metadata["CvrNcards"] = contestCvrTab.ncards().toString()
                it.info().metadata["CvrNvotes"] = contestCvrTab.nvotes().toString()
            }
            ContestWithAssertions(it, true).addStandardAssertions()
        }
    } // init

    override fun electionInfo() =
        ElectionInfo(
            name , AuditType.CLCA, ncards(),
            contestsUA.size,
            mvrSource = MvrSource.testPrivateMvrs
        )

    override fun cardStyles() = allStyles
    override fun cardPools(): List<CardPoolIF>? = null
    override fun countyAuditcenterPools(): List<CountyPools>? = countyPools
    override fun countyCvrPools(): List<CountyPools>? = cvrPools
    override fun contestsUA() = contestsUA
    override fun ncards() = ncards

    override fun cards(): CloseableIterator<AuditableCard> {
        // should we remove the votes?
        return CardIteratorfromCountyPools(countyPools, publisher, styles = allStyles)
    }

    override fun unsortedMvrsInternal() = null
    override fun unsortedMvrsExternal() = CardIteratorfromCountyPools(countyPools, publisher, styles = allStyles)

    // read each county's generated mvrs in and create the "cvr" CountyPool out of it
    // since the cvr generation is approximate, we will compare it with the original for accuracy
    private class ReadCountyPools(
        acPools: List<CountyPools>, // from the auditcenter
        publisher: Publisher,
        val infos: Map<Int, ContestInfo>,
        startingStyleId: Int
    ) : Iterator<CountyPools> {

        val dir = publisher.unsortedMvrsDirectory()
        val countyPoolIterator = acPools.iterator()
        var cardStyleId = startingStyleId

        val totalCvrTabs = mutableMapOf<Int, ContestTabulation>() // total over counties

        override fun next(): CountyPools {
            val countyPool = countyPoolIterator.next()
            val countyName = countyPool.countyName

            // these are the cvrs we generated
            val cardIter = readCardsCsvIterator("$dir/${countyName}.csv") { it } // dont need to add styles

            // the styles are from the CountyPools, but we want to replace them with the ones in the cvrs, and accurate count.
            // TODO also we want to replace the CountyPools styles with the cvr styles I think ??
            // in order to do that we will do the tabulateAuditableCards here and accumulate the styles actually used

            // could also make CardTabulationAndStyles, just need to supply the style name and id ??
            val cvrCardStyles = mutableMapOf<Set<Int>, CardStyle>()
            var cvrCount = 0
            val tabulous = CardTabulation(cardIter, infos) { card: AuditableCard ->
                val contestIdSet = card.contestIds.toSet()
                val cvrCardStyle = cvrCardStyles.getOrPut(contestIdSet) {
                    CardStyle("$countyName-cvrstyle$cardStyleId", cardStyleId++, contestIdSet, true)
                }
                cvrCardStyle.ncards++
                cvrCount++
            }
            totalCvrTabs.sumContestTabulations(tabulous.tabs)

            return CountyPools(countyName, countyPool.countyPoolId, tabulous.tabs, cvrCount, cvrCardStyles.values.toList())
        }

        override fun hasNext(): Boolean {
            return countyPoolIterator.hasNext()
        }
    }

    class CardIteratorfromCountyPools(
        countyPools: List<CountyPools>,
        publisher: Publisher,
        val styles: List<StyleIF>
    ) : CloseableIterator<AuditableCard> {

        val dir = publisher.unsortedMvrsDirectory()
        val counties = countyPools.map { it.countyName }.iterator()
        var innerIter = readCardsCsvIterator("$dir/${counties.next()}.csv") { it } // dont need to add styles


        override fun next(): AuditableCard {
            return innerIter.next()
        }

        override fun hasNext(): Boolean {
            if (innerIter.hasNext()) return true
            if (counties.hasNext()) {
                innerIter = readCardsCsvIterator("$dir/${counties.next()}.csv") { it } // dont need to add styles
                return hasNext()
            }
            return false
        }

        override fun close() {
            // NOOP
        }
    }

    fun createAndSaveUnsortedMvrs(
        countyPools: List<CountyPools>,
        publisher: Publisher
    ): Int {
        val dir = publisher.unsortedMvrsDirectory()
        validateOutputDir(Path(dir))

        var totalCards = 0
        countyPools.forEach { countyPool ->
            val outfile = "$dir/${countyPool.countyName}.csv"
            val poolIterator = CreateCardsForCountyPools(countyPool, totalCards)

            // TODO makePhantomCvrs(contests)
            val unsortedMvrIterator = Closer(poolIterator)
            val ncards = writeCardCsvFile(unsortedMvrIterator, outfile)
            totalCards += ncards
            logger.info { "createAndSave $ncards unsorted mvrs for ${countyPool.countyName} to ${outfile}" }
        }

        return totalCards
    }

    companion object {
        val logger = KotlinLogging.logger("CountyElectionSimCvrs")
    }
}

////////////////////////////////////////////////////////////////////
// Create audit where pools are from the county totals. May be CLCA or OneAudit
fun createCountyElectionSimCvrs(
    topdir: String,
    statewideInput: StatewideInput,
    creation: AuditCreationConfig,
    roundConfig: AuditRoundConfig,
    startFirstRound: Boolean = true,
    name: String,
    onlyCounty: String? = null,
) {
    val stopwatch = Stopwatch()
    clearDirectory(Path(topdir))
    Logging.addFileAppender("cases", "$topdir/logs.log")
    logger.info {"-------------- createCountyElectionSimCvrs $topdir"}

    val election =
        CountyElectionSim(statewideInput,  topdir, name=name,
            hasStyle = roundConfig.sampling.sampling == Sampling.consistent,
            onlyCounty = onlyCounty)

    createElectionRecord(election, topdir = topdir, roundConfig.sampling, clear = false) // cants clear because we have the mvrs written
    val config = Config(election.electionInfo(), creation, roundConfig)

    createAuditRecord(config, election, topdir = topdir, externalSortDir = topdir, sortManifest = true)

    writeStrataData(topdir, statewideInput.countyStrataMap.values.toList())
    val contestMap = election.contestsUA.associate { it.contest.info().name to it }

    // TODO field on election builder
    val countyPops = mutableMapOf<String, MutableMap<Int, Int>>() // county -> contest -> population
    writeCountyContestData(topdir, contestMap, statewideInput, countyPops)

    if (startFirstRound) {
        val result = startFirstRound(topdir)
        if (result.isErr) logger.error { result.toString() }
    }
    logger.info { "that took $stopwatch" }
}
