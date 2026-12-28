package org.cryptobiotic.rlauxe.co.county

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.co.state.CorlaStateContestInfoBuilder
import org.cryptobiotic.rlauxe.core.CardStyle.Companion.dummyStyle
import org.cryptobiotic.rlauxe.estimate.VunderBatches
import org.cryptobiotic.rlauxe.estimate.VunderPool
import org.cryptobiotic.rlauxe.irv.IrvContest
import org.cryptobiotic.rlauxe.util.*
import kotlin.collections.forEach

// suppose we have county -> style -> ncards
// then we can simulate cvrs using Vunder
// here they are all simulated ...
class CorlaCountyElectionSimCvrs(
    val countyInput: CountyInput,
    val stateInput: ElectionInput, // in order to do missing correctly, we need the countyTabs from stateInput,
    val stateContestInfoBuilder: CorlaStateContestInfoBuilder, // infos consistent across counties
    val mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    val contestNcards: Map<Int,Int>,
    val styles: List<StyleIF>
): ElectionBuilder {
    val variant = ElectionVariant(ElectionVariantEnum.Sim)

    val county: String = countyInput.countyName
    val contests: List<ContestIF>
    val cards = mutableListOf<AuditableCard>()

    val contestsUA: List<ContestWithAssertions>
    val ncards: Int

    init {
        val countyAcTabs = stateInput.countyTabsAllContests()[county]!!
        val converter = CountyTabsConverter(countyInput.countyName, countyAcTabs, stateInput, stateContestInfoBuilder.infosByName)
        val convertedCountyAcTabs: Map<Int, ContestTabulation> = converter.convertToContestTabulation(countyAcTabs)

        // make sure ncards is set on the contestTabs, its what CreateCardsForCountyPools uses
        convertedCountyAcTabs.values.forEach { contestTab ->
            val ncards = contestNcards[contestTab.contestId] ?: 0
            if (contestTab.nvotes() > ncards && ncards > 0 )
                println("${contestTab.contestId}: ${contestTab.nvotes()} > $ncards")
            contestTab.ncardsTabulated = ncards
        }

        val countyPool = CountyTabulation(
            countyName = county,
            countyPoolsId = countyPoolId++, // ??
            contestTabs = convertedCountyAcTabs,
            cardCount = countyInput.countyPopulation(),
            styles = styles,  // CardPool or CardStyle ??
        )

        val vunders = countyPool.contestTabs.mapValues {
            if (it.value.nvotes() > it.value.ncards())
                print("")
            it.value.votesAndUndervotes(null, it.value.ncards(), true)
        }
        val onePool = VunderPool(vunders, Pair(countyPool.countyName, countyPool.countyPoolsId), true)
        val vunderBatches = VunderBatches(countyPool.countyName, countyPool.styles, onePool)

        // use
        // CountyPools(countyName, countyPoolId, cvrsFromManifest.unredactedCvrTabs, cvrsFromManifest.unredactedCvrs.size, countyCardStyles)
        // class CreateCardsForCountyPools(val countyPool: CountyPools, val startCardno: Int) : Iterator<AuditableCard> {
        //                 CountyPools(
        //                    countyName = countyName,
        //                    countyPoolId = countyPoolId++,
        //                    contestTabs = countyContestTabs,
        //                    cardCount = countyCardCount,
        //                    styles = countyStyles,
        //                )

        // check how manifest size compares to sub style ncards ....
        val styleIter = styles.iterator()
        var currentStyle = styleIter.next()
        var styleCount = 0
        var index = 1
        countyInput.readManifestEntries().forEach { manifestEntry ->

            // data class AuditableCard (
            //    val id: String, // enough info to find the card for a manual audit.
            //    val location: String?, // enough info to find the card for a manual audit.
            //    val index: Int,  // index into the original, canonical list of cards, aka manifest index
            //    val prn: Long,   // psuedo random number
            //    val phantom: Boolean,
            //    val styleId: Int, // must have a styleId
            //    val contestIds: IntArray,   // these 3 form the cvr.votes map. will be empty if no cvr.
            //    val contestStarts: IntArray,
            //    val candidates: IntArray,
            //    val poolId: Int?, // must be set if its from a OneAudit CardPool; if not OneAudit, ok to set anyway for visibility
            //)

            if (styleCount < currentStyle.ncards()) {
                styleCount++
            } else if (styleIter.hasNext()) {
                currentStyle = styleIter.next()
                styleCount = 1
            } else {
                logger.warn{ "ran out of styles"} // dunno what to here
            }

            val card = AuditableCard(
                manifestEntry.imprintedId(),
                county,
                manifestEntry.location(),
                index++, 0, false,
                // counts on having the styleId already set ...
                //         val style = styleMap[Pair(card.county, card.styleId)]
                styleId = currentStyle.id,
                IntArray(0), IntArray(0),IntArray(0),
                dummyStyle
            )
            val cardWithSimVotes = vunderBatches.simulatePooledCard(card)
            cards.add(cardWithSimVotes)

            val mcard = ManifestCard.fromVotes(
                county=county,
                manifestEntry.imprintedId(),
                manifestEntry.location(),
                styleId = currentStyle.id,
                phantom=false,
                votes = null,
            )
            //val mcardWithSimVotes = vunderBatches.simulatePooledCard(mcard)
            //mcards.add(mcardWithSimVotes)
        }

        // val npops = mutableMapOf<Int, Int>() // count contests' population size TODO where do we get this ??
        ncards = cards.size // TODO using the total cards for the Contest Nc. When we have cvrs, we can get the contest card count from that. So dont use this for style based audits.
        //cardStyle = CardStyle(county, "Style", 1,allContestIds.toIntArray(), hasExactContests=false).setNcards(ncards)
        //cardPool = CardPool(county, "Pool", 2, hasExactContests=false, convertedCountyAcTabs, ncards)

        contests = makeContests(stateContestInfoBuilder.infos, convertedCountyAcTabs, ncards)

        // why no Npop ??
        contestsUA = makeContestWAs(contests, emptyMap(), emptyMap(), emptyList(), variant)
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
    override fun cardStyles() = styles // cardPools are also styleIFs
    override fun cardPools() = null
    override fun unsortedMvrsInternal() = null
    override fun unsortedMvrsExternal() = null

    override fun cards() = Closer(cards.iterator())
    override fun ncards() = ncards

    fun makeContests(
        infos: Map<Int, ContestInfo>,
        countyTabs: Map<Int, ContestTabulation>,
        ncards: Int // TODO bogus
    ): List<ContestIF> {

        val contests = mutableListOf<ContestIF>()
        countyTabs.forEach { (contestId, contestTab) ->
            val info = infos[contestId]!!
            val candVotes: Map<Int, Int> = contestTab.votes.filter { info.candidateIds.contains(it.key) } // remove Write-Ins
            if (ncards > 0 && candVotes.values.sum() <= info.voteForN * ncards) {
                // info.metadata["PoolPct"] = (100.0 * poolTotalCards / useNc).toInt().toString()
                val contest = if (info.isIrv) // TODO IRV
                    IrvContest(info, winners = listOf(0), ncards, Ncast = ncards, undervotes = 0) // TODO IRV this is fake...
                else
                    Contest(info, candVotes, ncards, ncards) // TODO bogus bogus
                contests.add(contest)
            }
        }
        return contests
    }

    companion object {
        private var countyPoolId = 1
        private val logger = KotlinLogging.logger("CorlaCountySimCvrs")
    }
}
