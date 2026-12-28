package org.cryptobiotic.rlauxe.co.county

import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.co.state.CorlaStateContestInfoBuilder
import org.cryptobiotic.rlauxe.core.CardStyle.Companion.dummyStyle
import org.cryptobiotic.rlauxe.irv.IrvContest
import org.cryptobiotic.rlauxe.util.*
import kotlin.collections.forEach

// create election out of a single county. Creates AuditRecord, not CountyAuditRecord.
// by writing to disk, we can redo individual counties if needed, before we do the state
class CorlaCountyElectionNoCvrs(
    val countyInput: CountyInput,
    val stateInput: ElectionInput, // in order to do missing correctly, we need the countyTabs from stateInput,
    val stateContestInfoBuilder: CorlaStateContestInfoBuilder, // infos consistent across counties
    val mvrSource: MvrSource = MvrSource.testPrivateMvrs,
    // val hasStyle: Boolean, // TODO
): ElectionBuilder {
    val variant = ElectionVariant(ElectionVariantEnum.OnePool)

    val county: String = countyInput.countyName
    val contests: List<ContestIF>
    val cards = mutableListOf<AuditableCard>()
    val mcards = mutableListOf<ManifestCard>()
    val cardPool: CardPool
    // val cardStyle: CardStyle

    val contestsUA: List<ContestWithAssertions>
    val ncards: Int

    init {
        val countyAcTabs = stateInput.countyTabsAllContests()[county]!!
        val converter = CountyTabsConverter(countyInput.countyName, countyAcTabs, stateInput, stateContestInfoBuilder.infosByName)
        val convertedCountyAcTabs: Map<Int, ContestTabulation> = converter.convertToContestTabulation(countyAcTabs)
        val allContestIds = convertedCountyAcTabs.keys.toList()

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

            val card = AuditableCard(
                manifestEntry.imprintedId(),
                county,
                manifestEntry.location(),
                index++, 0, false,
                styleId = 2,
                IntArray(0), IntArray(0),IntArray(0),
                dummyStyle,
            )
            cards.add(card)

            val mcard = ManifestCard.fromVotes(
                county=county,
                manifestEntry.imprintedId(),
                manifestEntry.location(),
                styleId = 2,
                phantom=false,
                votes = null,
            )
            mcards.add(mcard)

        }

        // val npops = mutableMapOf<Int, Int>() // count contests' population size TODO where do we get this ??
        ncards = cards.size // TODO using the total cards for the Contest Nc. When we have cvrs, we can get the contest card count from that. So dont use this for style based audits.
        // cardStyle = CardStyle(county, "Style", 1,allContestIds.toIntArray(), hasExactContests=false).setNcards(ncards)

        cardPool = CardPool(county, "Pool", 2, hasExactContests=false, convertedCountyAcTabs, ncards)

        contests = makeContests(stateContestInfoBuilder.infos, convertedCountyAcTabs, ncards)

        contestsUA = makeContestWAs(contests, emptyMap(), emptyMap(), listOf(cardPool), variant)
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
    override fun cardStyles() = listOf(cardPool) // cardPools are also styleIFs
    override fun cardPools() = listOf(cardPool)
    override fun unsortedMvrsInternal() = null
    override fun unsortedMvrsExternal() = null

    override fun cards() = Closer(cards.iterator())
    override fun mcards() = Closer(mcards.iterator())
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
}
