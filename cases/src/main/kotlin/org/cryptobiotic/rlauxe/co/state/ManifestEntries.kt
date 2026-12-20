package org.cryptobiotic.rlauxe.co.state

import org.cryptobiotic.rlauxe.auditcenter.ManifestBatch
import org.cryptobiotic.rlauxe.auditcenter.readCountyManifestCsv
import org.cryptobiotic.rlauxe.co.cvr.CorlaCountyCvrsIF
import org.cryptobiotic.rlauxe.co.cvr.CvrRow
import org.cryptobiotic.rlauxe.util.nfz
import kotlin.collections.forEach

// Create ManifestEntries from the county manifest, used to match with CVRs
interface ManifestEntry: Comparable<ManifestEntry> {
    fun imprintedId(): String
    fun location(): String
    fun matched(): Boolean
    fun setMatched(match: Boolean)
    fun tab(): Int // needed ??
}

// TODO is there no difference except in 2020 Garfield ??
data class ClearBallotEntry(val tab: Int, val batch: String, val record: Int, val location: String): ManifestEntry {
    private var matched = false // did we find a match yet?

    constructor(cvr: CvrRow) : this(cvr.tabulatorNum, cvr.batchId, cvr.recordId, "") {
        if (cvr.imprintedId != imprintedId())
            println("Garfield ${cvr.imprintedId} != ${imprintedId()}")
    }

    override fun imprintedId(): String {
        val plusValue = 10_000 + 2*record+1
        return "$batch+$plusValue"
    }
    override fun location() = location
    override fun matched() = matched
    override fun setMatched(match: Boolean) { matched = match }
    override fun tab() = 1

    override fun compareTo(other: ManifestEntry): Int {
        return imprintedId().compareTo(other.imprintedId())
    }
}

// County,Device ID,Batch,# of Ballot Cards,Location
// Garfield ,1,VBM-0001,50,1
//
// County,Tabulator ID,Batch,# of Ballot Cards,Location
//Lincoln,200,1,25,"RLA Cabinet, Door 1"

class ClearBallotEntries(manifestSource: String): ManifestEntries(manifestSource), Iterable<ManifestEntry> {

    override fun makeEntry(tab: Int, batch: String, record: Int, location: String) : ManifestEntry {
        return ClearBallotEntry(tab, batch, record, location)
    }

    override fun makeEntry(cvrrow: CvrRow) : ManifestEntry {
        return ClearBallotEntry(cvrrow)
    }
}

// County,Tabulator ID,Batch,# of Ballot Cards,Location
// Lake,200,1,25,Bin1
// assumes String, Int, String Int, String
data class DominionEntry(val tab: Int, val batch: String, val record: Int, val location: String): ManifestEntry {
    private var matched = false // did we find a match yet?
    private val sorter: String

    init {
        var tsorter = ""
        try {
            val batchAsInt = batch.toInt()
            tsorter = (1000_000 * tab + 1000 * batchAsInt + record).toString()
        } catch (e: Throwable) {
            tsorter = nfz(tab,4) + batch + nfz(record,4)
        }
        sorter = tsorter
    }

    constructor(cvr: CvrRow) : this(cvr.tabulatorNum, cvr.batchId, cvr.recordId, "")

    override fun imprintedId() = "$tab-$batch-$record"
    override fun location() = location
    override fun matched() = matched
    override fun setMatched(match: Boolean) { matched = match }
    override fun tab() = tab

    override fun compareTo(other: ManifestEntry): Int {
        return sorter.compareTo((other as DominionEntry).sorter)
    }
}

// canonical order of county manifest
open class ManifestEntries(val manifestBatches: List<ManifestBatch>): Iterable<ManifestEntry> {
    val totalCards = manifestBatches.sumOf{ it.nballotCards }
    val batchMap: Map<Pair<Int, String>, ManifestBatch>

    constructor(manifestSource: String): this( readCountyManifestCsv(manifestSource) )

    init {
        batchMap = manifestBatches.associate{ Pair(it.tabulatorNum, it.batchId) to it}
    }

    fun contains(row: CvrRow): Boolean {
        return contains(row.tabulatorNum, row.batchId, row.recordId)
    }

    fun contains(tab: Int, batch:String, record: Int): Boolean {
        val mb = batchMap[Pair(tab, batch)] ?: return false
        return record > 0 && record <= mb.nballotCards
    }

    fun uppercase(): ManifestEntries{
        val upperBatches = manifestBatches.map { it.copy( batchId = it.batchId.uppercase() ) }
        return ManifestEntries(upperBatches)
    }

    open fun makeEntry(tab: Int, batch: String, record: Int, location: String) : ManifestEntry {
        return DominionEntry(tab, batch, record, location)
    }

    open fun makeEntry(cvrrow: CvrRow) : ManifestEntry {
        return DominionEntry(cvrrow)
    }

    override fun iterator(): Iterator<ManifestEntry> = MEiterator( manifestBatches.iterator() )

    inner class MEiterator(val batchIterator: Iterator<ManifestBatch>) : Iterator<ManifestEntry> {
        var batch: ManifestBatch? = null
        var recordNo = 1

        init {
            if (batchIterator.hasNext()) batch = batchIterator.next()
        }

        override fun next(): ManifestEntry {
            return makeEntry(batch!!.tabulatorNum, batch!!.batchId.replace(',', ';'), recordNo++, batch!!.location.replace(',', ';'))
        }

        override fun hasNext(): Boolean {
            if (recordNo <= batch!!.nballotCards) return true
            if (batchIterator.hasNext()) {
                batch = batchIterator.next()
                recordNo = 1
                return true
            }
            batch = null
            return false
        }
    }

    fun manifestCounts(corlaCvrs: CorlaCountyCvrsIF, report: MutableList<String>? = null, showUnmatched:Boolean = false): ManifestCounts {
        val manifestIdMap = mutableMapOf<String, ManifestEntry>()
        val meiter = MEiterator(manifestBatches.iterator())
        while (meiter.hasNext()) {
            val me2 = meiter.next()
            manifestIdMap[me2.imprintedId()] = me2
        }

        var countMiss = 0 // count of Cvrs not in the manifest
        var countDup = 0  // count of duplicate ids in the Cvrs
        val missedIds = mutableListOf<ManifestEntry>()
        corlaCvrs.cvrs().forEach { cvrrow ->
            val manifestMatch = manifestIdMap[cvrrow.imprintedId]
            if (manifestMatch != null) {
                if (manifestMatch.matched()) countDup++
                manifestMatch.setMatched(true)
            } else {
                countMiss++
                missedIds.add(makeEntry(cvrrow))
            }
        }

        // check redacted rows are in manifest (and missing)
        var countUnknownRedaction = 0
        var countRedactionDup = 0
        corlaCvrs.redaction().redactedRows().forEach { cvrrow ->
            val manifestMatch = manifestIdMap[cvrrow.imprintedId]
            if (manifestMatch != null) {
                if (manifestMatch.matched()) countRedactionDup++
            } else {
                countUnknownRedaction++
                // throw RuntimeException("redaction ${cvrrow.imprintedId} not in manifest") // temp ??
            }
        }

        var unmatched = 0
        val redactedIDs = mutableListOf<ManifestEntry>()
        manifestIdMap.values.forEach { mid ->
            if (!mid.matched()) {
                redactedIDs.add(mid)
                unmatched++
            }
        }

        if (report != null) {
            var count = 1
            var currentTab =  0
            missedIds.sorted().forEach { mid ->
                if (mid.tab() != currentTab) {
                    report.add("")
                    count = 1
                }
                currentTab = mid.tab()
                if (count % 1000 == 1) report.add("$count  didnt find cvr imprintedId '${mid.imprintedId()}' in manifest")
                count++
            }

            if (showUnmatched) {
                report.add("")
                var count = 1
                manifestIdMap.values.forEach { mid ->
                    if (!mid.matched()) {
                        report.add("$count  mvr '${mid.imprintedId()}' has no match in the CVRs")
                        count++
                    }
                }
            }

            report.add("")
            report.add("cvrs not found in manifest= $countMiss")
            report.add("cvrs found in manifest=${manifestIdMap.size - countMiss}")
            report.add("manifest entries without matching unredacted cvr= $unmatched")
            report.add("")
            report.add("redactedCvrs= ${corlaCvrs.redaction().redactedRows().size}; not found in manifest= $countUnknownRedaction")
            report.add("count duplicate cvr id=$countDup count duplicate redacted cvr id=$countRedactionDup")
            report.add("-------------------------------------------------------------------------------")
        }
        val countCvrsInManifest = totalCards - unmatched
        return ManifestCounts(this.totalCards, unmatched, countCvrsInManifest, countMiss, unmatched, manifestIdMap, redactedIDs)
    }
}

data class ManifestCounts(
    val totalEntries: Int,                    // total entries in the manifest
    val unmatched: Int,                       // count of Manifest entries not in the Cvrs; presumed to be == redacted CVRs
    val countCvrsInManifest: Int,             // count of Cvrs that match entries in the Manifest
    val cvrNoManifest: Int,                   // cvrs without matching manifest entry
    val manifestNoCvr: Int,                   // manifest entries without matching cvr
    val match: Map<String, ManifestEntry>,    // imprintedId -> ManifestEntry
    val redactedIds: List<ManifestEntry>      // didnt match a cvr, assume to be in the redactions
)