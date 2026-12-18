package org.cryptobiotic.rlauxe.sf

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.*
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.dominion.CvrExport
import org.cryptobiotic.rlauxe.oneaudit.OneAuditPoolFromCvrs
import org.cryptobiotic.rlauxe.dominion.cvrExportCsvIterator
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.dominion.CvrExportToCardAdapter
import org.cryptobiotic.rlauxe.util.CardTabulation
import org.cryptobiotic.rlauxe.util.CloseableIterator
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.TransformingIterator
import org.cryptobiotic.rlauxe.util.nfz
import kotlin.Boolean
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.forEach
import kotlin.collections.toList

private val logger = KotlinLogging.logger("CreateSfprecinctOA")

// obsolete ?? TODO: revive ?? Perhaps can just add a variation thats uses one or the other
// group cards into precincts from the "precinctPortionId", use precincts as the pools
class CreatePrecinctAndStyle(
    castVoteRecordZip: String,
    contestManifestFilename: String,
    candidateManifestFile: String,
    val cvrExportCsv: String,
    val auditType: AuditType,
    val poolsHaveOneCardStyle: Boolean,
    val mvrSource: MvrSource = MvrSource.testPrivateMvrs,
): ElectionBuilder {

    val cardPoolMapByName: Map<String, OneAuditPoolFromCvrs>
    val cardPoolBuilders: List<OneAuditPoolFromCvrs>
    val cardPools: List<CardPool>
    val styleMap: Map<Set<Int>, CardStyle>
    //  val cardStyles: List<CardStyleIF>
    val contestsUA: List<ContestWithAssertions>
    val ncards: Int

    val ballotStyles: Map<Int, IntArray> = // ballot style id -> contest Ids
        readBallotTypeContestManifestUnwrapped("src/test/data/SF2024/manifests/BallotTypeContestManifest.json")!!
            .ballotStyles

    init {
        val (contestNcs, contestInfos) = makeContestInfos(
            castVoteRecordZip,
            contestManifestFilename,
            candidateManifestFile
        )
        val infos = contestInfos.associateBy { it.id }

        val (precinctPools, allCvrTabs, styles, unpool) = createPrecinctPools(
            infos,
            cvrExportCsv,
            poolsHaveOneCardStyle,
        )

        cardPoolMapByName = precinctPools
        cardPoolBuilders = cardPoolMapByName.values.toList()
        styleMap = styles
        //  cardStyles = styles.values.toList()

        // the full and complete AuditableCard, merged with the pools
        val auditableCardIter: CloseableIterator<AuditableCard> = createCards(auditType)

        val cardTabulation = CardTabulation(auditableCardIter, infos) { }
        val manifestTabs = cardTabulation.tabs
        val count = cardTabulation.cvrCount
        // val (manifestTabs, count) = tabulateCardsAndCount( auditableCardIter, infos)
        val contestNbs = manifestTabs.mapValues { it.value.ncardsTabulated }
        // println("contestNbs= ${contestNbs}")
        this.ncards = count

        // make contests based on cvr tabulations
        cardPools = cardPoolBuilders.map { it.toOneAuditPool() } // TODO not sure why need to convert
        contestsUA = if (auditType.isClca()) {
            makeClcaContestsSF(infos, allCvrTabs, contestNcs, contestNbs).sortedBy { it.id }
        } else if (auditType.isOA()) {
            makeOneAuditContestsSF(infos, allCvrTabs, contestNcs, contestNbs, unpool, cardPools).sortedBy { it.id } // TODO
        } else {
            makePollingContestsSF(infos, allCvrTabs, contestNcs, contestNbs).sortedBy { it.id }
        }
    }

    fun createPrecinctPools(
        contestInfos: Map<Int, ContestInfo>,
        cvrExportCsv: String,
        poolsHaveOneCardStyle: Boolean,
    ): PrecinctData {
        // TODO cardStyles need to be for all cvrs
        val cardStyles = mutableMapOf<Set<Int>, CardStyle>() // contests.hashCode -> contests
        val precinctPools: MutableMap<String, OneAuditPoolFromCvrs> = mutableMapOf()
        val unpool = OneAuditPoolFromCvrs(SF, "unpool", 0, true, contestInfos)

        val allCvrTabs = mutableMapOf<Int, ContestTabulation>()
        var cardCount = 0
        var poolCount = 0
        cvrExportCsvIterator(cvrExportCsv).use { cvrIter ->
            while (cvrIter.hasNext()) {
                cardCount++
                val cvrExport: CvrExport = cvrIter.next()
                if (cvrExport.group == 1) {
                    poolCount++
                    val cardStyle = cardStyles.getOrPut(cvrExport.votes.keys) { CardStyle.from(SF, cardStyles.size + 1, cvrExport.votes.keys) }
                    val poolName = poolName(cvrExport.precinctPortionId, cardStyle)
                    val pool = precinctPools.getOrPut(poolName) {
                        OneAuditPoolFromCvrs(SF, poolName, precinctPools.size + 1, poolsHaveOneCardStyle, contestInfos)
                    }
                    pool.accumulateVotes(cvrExport.toCvr(null, cvrExport.id))
                } else {
                    unpool.accumulateVotes(cvrExport.toCvr(null, cvrExport.id))
                }
                cvrExport.votes.forEach { (id, cands) ->
                    val contestTab = allCvrTabs.getOrPut(id) { ContestTabulation(contestInfos[id]!!) }
                    contestTab.addVotes(cands, phantom=false)
                }
            }
        }
        println("cardCount $cardCount poolCount $poolCount")

        return PrecinctData(precinctPools, allCvrTabs, cardStyles, unpool)
    }

    fun poolName(precinctPortionId: Int, cardStyle: CardStyle) = "precinct${nfz(precinctPortionId, 3)}-style${nfz(cardStyle.id().second,2)}"

    data class PrecinctAndStyle(val precinctId: Int, val cardStyle: Set<Int>)

    data class PrecinctData(val pools: Map<String, OneAuditPoolFromCvrs>, val tabs: Map<Int, ContestTabulation>, val styles: Map<Set<Int>, CardStyle>,
                            val unpool: OneAuditPoolFromCvrs)

    override fun electionInfo() = ElectionInfo(
        "SF24-PrecinctOA", auditType, ncards(), contestsUA.size, cvrsContainUndervotes = true,
        mvrSource = mvrSource
    )

    override fun cardStyles() = styleMap.values.toList() // cardStyles
    override fun cardPools() = if (auditType.isOA()) cardPoolBuilders else null // always the oa pools ??
    override fun contestsUA() = contestsUA
    override fun cards() = createCards(auditType)
    override fun ncards() = ncards

    fun createCards(auditType: AuditType): CloseableIterator<AuditableCard> {
        val cvrExportIter = cvrExportCsvIterator(cvrExportCsv)
        val poolCounts = mutableMapOf<String, Int>() // to assign index within the poool
        val convertPoolIds = auditType.isOA()
        var countIndex = 0

        // TODO compare to CreateSfElection.createCards(); replacing CvrExportToCardAdapter and merge
        // converts CvrExport to CardWithBatchName, adds poolId, styleName, location
        // val cardIter = CvrExportToCardAdapter(cvrExportIter, cardPools(), auditType.isOA())

        val transformer = TransformingIterator<CvrExport, AuditableCard>(cvrExportIter) { cvrExport ->
            // TODO cardStyleMap must include all ccvrs
            val cardStyle = styleMap[cvrExport.votes.keys]!!
            val pool = if (cvrExport.group != 1) null else {
                val poolName = poolName(cvrExport.precinctPortionId, cardStyle)
                cardPoolMapByName[poolName]!!
            }
            val poolId = pool?.poolId
            val styleId = pool?.poolId ?: CardStyle.fromCvrStyle.id

            val hasCvr = auditType.isClca() || (auditType.isOA() && poolId == null)
            val votes = if (hasCvr) cvrExport.votes else null  // removes votes for pooled data

            // Add location as poolName + index
            val location = if (!convertPoolIds || pool == null) "" else {
                val poolCount =  poolCounts.getOrPut(pool.name()) { 0 }
                poolCounts[pool.name()] = poolCount + 1
                "${pool.name()} position${poolCount+1}"
            }

            val (contestIds, contestStarts, candidates) = if (votes != null)
                makeFromVotes(votes)
            else
                Triple(IntArray(0), IntArray(0), IntArray(0), )

            AuditableCard(
                cvrExport.id,
                SF,
                location,
                countIndex++,
                0,
                phantom = false,
                styleId = styleId,
                contestIds, contestStarts, candidates,
                poolId = poolId,
            ).setStyle(cardStyle)
        }

        return transformer
    }

    // TODO add optional fuzz or some other error method?
    // the cvrExports are the private mvrs; must be in same order as createCards
    override fun unsortedMvrsExternal() = null
    override fun unsortedMvrsInternal(): List<AuditableCard> {
        val cvrExportIter = cvrExportCsvIterator(cvrExportCsv)
        val cardIter = CvrExportToCardAdapter(cvrExportIter, cardPools(), styleMap, auditType.isOA())

        val unsortedMvrs = mutableListOf<AuditableCard>()
        cardIter.use { iter ->
            while( iter.hasNext()) { unsortedMvrs.add (iter.next()) }
        }
        return unsortedMvrs
    }
}