@file:OptIn(ExperimentalSerializationApi::class)

package org.cryptobiotic.rlauxe.dominion

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.unwrap
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.unpooled
import org.cryptobiotic.rlauxe.core.Cvr
import org.cryptobiotic.rlauxe.sf.ContestManifest
import org.cryptobiotic.rlauxe.util.ErrorMessages
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

const val cvrExportCsvFile = "cvrExport.csv"
const val COUNTY = "sf"

// this reads CvrExport_xxxxx.json files exported by Dominion.
// we are getting these files from san francisco (SF2024).
// We derive CvrExports from them, and serialize to csv files.

// // DominionCvrExportJsonSummary ??
class DominionCvrExportJsonSummary(
    var ncvrs: Int,  // number of CVRs created
    var ncards: Int,  // number of Card objects; all the Cards in a Session become one CVR
    val contestSums: MutableMap<Int, ContestSummary>,
    val cvrExports: List<CvrExport>,
) {
    constructor(): this(0, 0, mutableMapOf<Int, ContestSummary>(), emptyList())

    fun add(other: DominionCvrExportJsonSummary) {
        ncvrs += other.ncvrs
        ncards += other.ncards
        other.contestSums.forEach { id, osumm ->
            val csumm = contestSums.getOrPut(id) { ContestSummary(id) }
            csumm.add(osumm)
        }
    }

    override fun toString() = buildString {
        appendLine("DominionCvrSummary ncvrs=$ncvrs ncards=$ncards cvrs=$cvrExports")
        contestSums.toSortedMap().forEach { (_, summary) ->
            appendLine("  $summary")
        }
    }
}

// intermediate CVR representation for DominionCvrExport from Json
data class CvrExport(
    val id: String,
    val group: Int,
    val ballotStyleId: Int, // TODO can this be used as a ballotStyle ??
    val precinctPortionId: Int,
    val votes: Map<Int, IntArray>
) {

    // Calculate the pool name from the cvr id. Could pass in a function (CvrExport) -> pool name
    fun poolKey(): String {
        if (group == 2) return unpooled
        val lastIdx = id.lastIndexOf('-')
        return id.substring(0, lastIdx)
    }

    fun contestIdSet() = votes.keys.toSet()

    // only used in test
    fun toAuditableCard(index: Int, prn: Long, phantom: Boolean = false, pools: Map<String, Int>? = null, showPoolVotes: Boolean = true): AuditableCard {
        //val contests = votes.map { it.key }.toIntArray()
        //val poolkey = poolKey()
        val poolId = if (pools == null || group != 1) null else pools[ poolKey() ]  // TODO not general
        // TODO if you want to delete the votes, add an adapter
        val useVotes = if (poolId == null || showPoolVotes) votes else null
        return AuditableCard.fromVotes(id, COUNTY, "", index, prn, phantom, styleId=ballotStyleId, poolId=poolId, votes=useVotes)
    }

    fun toCvr(pools: Map<String, Int>? = null , convertId: String) : Cvr {
        val poolId = if (pools == null || group != 1) null else pools[ poolKey() ] // TODO not general
        return Cvr(convertId, votes, phantom=false, if (poolId==null) null else Pair(COUNTY, poolId))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CvrExport

        if (group != other.group) return false
        if (id != other.id) return false
        if (votes.size != other.votes.size) return false
        for ((contestId, candidates) in votes) {
            if (!candidates.contentEquals(other.votes[contestId])) return false
        }

        return true
    }

    override fun hashCode(): Int {
        var result = group
        result = 31 * result + id.hashCode()
        votes.forEach { (contestId, candidates) -> result = 31 * result + contestId.hashCode() + candidates.contentHashCode() }
        return result
    }

}


// The id is from Contest.Id
data class ContestSummary(val id: Int) {
    var ncards = 0 // number of Card objects with this Contest
    var undervotes = 0
    var overvotes = 0
    var isOvervote = 0
    var isBlank = 0

    fun add(other: ContestSummary) {
        require(id == other.id)
        ncards += other.ncards
        undervotes += other.undervotes
        overvotes += other.overvotes
        isOvervote += other.isOvervote
        isBlank += other.isBlank
    }

    override fun toString() = buildString {
        append("ContestSummary $id ncards=$ncards undervotes=$undervotes overvotes=$overvotes isOvervote=$isOvervote isBlank = $isBlank")
    }
}

//////////////////////////////////////////////////////////////////////////////
// JSON serialization

@Serializable
data class DominionCvrExportJson(
    val Version: String,
    val ElectionId: String,
    val Sessions: List<Session>,
) {
    override fun toString() = buildString {
        appendLine("DominionCvrJson(Version='$Version', ElectionId='$ElectionId')")
        Sessions.forEach { append("  $it") }
    }
}

// Each Session object contains the following attributes:
// TabulatorId: the tabulator id, same as the one used in the manifest
// BatchId: the batch id, unique for a given tabulator id.
// RecordId: the CVR id within the batch.
// CountingGroupId: the counting group id, same as the one used in the manifest.
// ImageMask: the file mask for finding the associated images with this session.
// Original element, contains the original state of the CVR data for this session.
// Modified element (optional), contains the modified state of the CVR data for this session.

@Serializable
data class Session(
    val TabulatorId: Int,
    val BatchId: Int,
    val RecordId: String,
    val CountingGroupId: Int, // 1="Election Day", 2="Vote by Mail" from CountingGroupManifest.json
    val ImageMask: String,
    val SessionType: String,
    val VotingSessionIdentifier: String,
    val UniqueVotingIdentifier: String,
    val Original: Cards,
    val Modified: Cards?,
) {
    override fun toString() = buildString {
        appendLine("Session(TabulatorId=$TabulatorId, BatchId=$BatchId, RecordId='$RecordId', CountingGroupId=$CountingGroupId, ImageMask='$ImageMask', SessionType='$SessionType', VotingSessionIdentifier='$VotingSessionIdentifier', UniqueVotingIdentifier='$UniqueVotingIdentifier')")
        appendLine("    $Original")
    }
}

// Original/Modified element:
// This element contains attributes that can be potentially be modified during adjudication/conditional voting management:
//  PrecinctPortionId: the precinct portion id, same as the one used in the manifest.
//  BallotTypeId: the ballot type id, same as the one used in the manifest.
//  IsCurrent: set to true, if this element represents the current state of the CVR.
//  Contest elements. Lists all contests for the current ballot type.

@Serializable
data class Cards (
    val PrecinctPortionId: Int, // presumably from PrecinctPortionManifest
    val BallotTypeId: Int,  // from BallotTypeManifest.json; points to BallotTypeContestManifest.json
    val IsCurrent: Boolean,
    val Cards: List<Card>,
) {
    override fun toString() = buildString {
        appendLine("Cards(PrecinctPortionId=$PrecinctPortionId, BallotTypeId=$BallotTypeId, IsCurrent=$IsCurrent)")
        Cards.forEach { append("    $it") }
    }
}

@Serializable
data class Card(
    val Id: Int,
    val KeyInId: Int,
    val PaperIndex: Int,
    val Contests: List<ExportJsonContest>,
) {
    override fun toString() = buildString {
        appendLine("Card(Id=$Id, KeyInId=$KeyInId, PaperIndex=$PaperIndex)")
        Contests.forEach { append("      $it") }
    }
}

// Contest:
// This element represents a marked contest. Contains the following attributes:
//  Id: contest identifier, as used in the manifest file.
//  Marks: list of marked (explicitly/implicitly) in this contest.
// Note: explicit marks mean when the voter filled in the voting box directly.
// Implicit means when the voting box was implied by a straight party ticket selection.
@Serializable
data class ExportJsonContest(
    val Id: Int,
    val ManifestationId: Int,
    val Undervotes: Int,
    val Overvotes: Int,
    val OutstackConditionIds: List<Int>,
    val Marks: List<Mark>
) {
    override fun toString() = buildString {
        appendLine("Contest(Id=$Id, ManifestationId=$ManifestationId, Undervotes=$Undervotes, Overvotes=$Overvotes)")
        Marks.forEach { append("        $it") }
    }
}

// Mark element
// CandidateId: indicates the candidate the mark is for (if a write-in position is resolved to a
//   qualified write-in the candidate id will point to a qualified write-in).
// PartyId: indicates party affiliation. If not party affiliation then this will be 0.
// Rank: indicates rank; will be 1 by default, will only contain values higher than 1 if ranked voting is used.
// WriteinIndex: if mark is for write-in position (or qualified write-in) this attribute indicates which
//   write-in position in the contest (0 means first, 1 means second position, etc.)
// MarkDensity: percentage that voting box was filled.
// WriteinDensity: percentage that write-in area was filled in. Attribute exists only if it is a write-in position.
// IsAmbiguous: a Boolean value indicating whether mark is ambiguous.
// IsVote: a Boolean value indicating whether the mark produced a vote. Note: an implicit selection
//   because of straight party vote would also be set to true. Any mark above the max threshold will
//   be true in a ranked choice voting contest
@Serializable
data class Mark(
    val CandidateId: Int,
    val ManifestationId: Int,
    val PartyId: Int?,
    val Rank: Int,
    val MarkDensity: Int,
    val IsAmbiguous: Boolean,
    val IsVote: Boolean,
    val OutstackConditionIds: List<Int>,
) {
    override fun toString() = buildString {
        appendLine("Mark(CandidateId=$CandidateId, ManifestationId=$ManifestationId, PartyId=$PartyId, Rank=$Rank, MarkDensity=$MarkDensity, IsAmbiguous=$IsAmbiguous, IsVote=$IsVote)")
    }
}

// remove candidate duplicates on IRV contests.
fun DominionCvrExportJson.import(contestManifest: ContestManifest) : DominionCvrExportJsonSummary {
    val irvContests = contestManifest.irvContests
    var ncards = 0
    val cvrs = mutableListOf<CvrExport>()
    val contestSums = mutableMapOf<Int, ContestSummary>()

    Sessions.forEach { session ->
        val votes = mutableMapOf<Int, IntArray>()
        val cards = if (session.Original.IsCurrent) session.Original else session.Modified
        if (cards != null) {
            cards.Cards.forEach { card ->
                ncards++
                card.Contests.forEach { contest ->
                    val contestM = contestManifest.contests[contest.Id]!!
                    val contestSum = contestSums.getOrPut(contest.Id) { ContestSummary(contest.Id) }
                    contestSum.ncards++
                    contestSum.undervotes += contest.Undervotes
                    contestSum.overvotes += contest.Overvotes

                    var isBlank = true
                    var validMarks = 0
                    if (irvContests.contains(contest.Id)) {
                        val contestVoteAndRank = mutableListOf<Pair<Int, Int>>()
                        contest.Marks.forEach { mark ->
                            if (mark.IsVote) {
                                contestVoteAndRank.add(Pair(mark.Rank, mark.CandidateId))
                                isBlank = false
                            }
                        }
                        // sort candidate ids by rank, remove duplicates
                        val sortedVotes = contestVoteAndRank.sortedBy { it.first }.map { it.second }
                        val sortedNoDups = removeDuplicates(sortedVotes)
                        votes[contest.Id] = sortedNoDups.toIntArray()
                        validMarks = sortedNoDups.toIntArray().size
                    } else {
                        val contestVotes = mutableListOf<Int>()
                        contest.Marks.forEach { mark ->
                            if (mark.IsVote) {
                                contestVotes.add(mark.CandidateId)
                                isBlank = false
                            }
                        }
                        votes[contest.Id] = contestVotes.toIntArray()
                        validMarks = contestVotes.toIntArray().size

                    }
                    if (isBlank) contestSum.isBlank++
                    if (contestM.NumOfRanks > 0) {
                        if (validMarks > contestM.NumOfRanks) contestSum.isOvervote++ // NumOfRanks not accurate I think, should use NumCandidates
                    } else {
                        if (validMarks > contestM.VoteFor) contestSum.isOvervote++
                    }
                }
            }

            val recordId = if (session.RecordId != "X") session.RecordId else {
                val startIdx = session.ImageMask.lastIndexOf("Images") + 6 + 1 // + 1 for the directory character
                val endIdx = session.ImageMask.lastIndexOf("*.*")
                session.ImageMask.substring(startIdx, endIdx)
            }
            cvrs.add(CvrExport("${session.TabulatorId}-${session.BatchId}-${recordId}", session.CountingGroupId,
                cards.BallotTypeId, cards.PrecinctPortionId, votes))
        }
    }
    return DominionCvrExportJsonSummary(cvrs.size, ncards, contestSums, cvrs)
}

fun removeDuplicates(svotes : List<Int> ) : List<Int> {
    val result = mutableListOf<Int>()
    svotes.forEach { if (!result.contains(it)) result.add(it) }
    return result
}

fun convertCvrExportJsonToCvrExports(inputStream: InputStream, contestManifest: ContestManifest): Iterator<CvrExport> {
    val result: Result<DominionCvrExportJson, ErrorMessages> = readDominionCvrJsonStream(inputStream)
    val dominionCvrs = if (result .isOk) result.unwrap()
        else throw RuntimeException("Cannot read DominionCvrJson err = $result")

    val summary = dominionCvrs.import(contestManifest)
    return summary.cvrExports.iterator()
}

// read CvrExport JSON inputStream and append CvrExport csv to outputStream
fun convertCvrExportJsonToCsv(inputStream: InputStream, outputStream: OutputStream, contestManifest: ContestManifest): DominionCvrExportJsonSummary {
    val result: Result<DominionCvrExportJson, ErrorMessages> = readDominionCvrJsonStream(inputStream)
    val dominionCvrs = if (result .isOk) result.unwrap()
    else throw RuntimeException("Cannot read DominionCvrJson err = $result")

    val summary = dominionCvrs.import(contestManifest)
    summary.cvrExports.forEach {
        outputStream.write(it.toCsv().toByteArray()) // UTF-8
    }
    return summary
}

fun Session.import(irvContests: Set<Int>): List<Cvr> {
    val result = mutableListOf<Cvr>()
    this.Original.Cards.forEach { card ->
        val votes = mutableMapOf<Int, IntArray>()
        card.Contests.forEach { contest ->
            if (irvContests.contains(contest.Id)) {
                // dont allow multiple votes for same candidate
                val contestVoteAndRank = mutableMapOf<Int, Int>() // candId -> rank
                contest.Marks.forEach { mark ->
                    contestVoteAndRank[mark.CandidateId] = mark.Rank
                }
                val sortedVotes = contestVoteAndRank.entries.sortedBy { it.value } // sort by rank
                votes[contest.Id] = sortedVotes.map{ it.key }.toIntArray() // make ranked candidates into intArray
            } else {
                // dont allow multiple votes for same candidate
                val candVotes = mutableSetOf<Int>()
                contest.Marks.forEach { mark ->
                    candVotes.add(mark.CandidateId)
                }
                votes[contest.Id] = candVotes.toIntArray()
            }
        }
        result.add(Cvr("${this.TabulatorId}-${this.BatchId}-${card.Id}", votes, false))
    }
    return result
}

//////////////////////////////////////////////////////////////////////////////////////////////

fun readDominionCvrJsonFile(filename: String): Result<DominionCvrExportJson, ErrorMessages> {
    val errs = ErrorMessages("readDominionCvrJsonFile '${filename}'")
    val filepath = Path.of(filename)
    if (!Files.exists(filepath)) {
        return errs.add("file does not exist")
    }
    val jsonReader = Json { explicitNulls = false; ignoreUnknownKeys = true }

    return try {
        Files.newInputStream(filepath, StandardOpenOption.READ).use { inp ->
            val json = jsonReader.decodeFromStream<DominionCvrExportJson>(inp)
            if (errs.hasErrors()) Err(errs) else Ok(json)
        }
    } catch (t: Throwable) {
        errs.add("Exception= ${t.message} ${t.stackTraceToString()}")
    }
}

fun readDominionCvrJsonStream(inputStream: InputStream): Result<DominionCvrExportJson, ErrorMessages> {
    val errs = ErrorMessages("readDominionCvrJsonFile from inputStream")
    val jsonReader = Json { explicitNulls = false; ignoreUnknownKeys = true }

    return try {
        inputStream.use { input ->
            val json = jsonReader.decodeFromStream<DominionCvrExportJson>(input)
            if (errs.hasErrors()) Err(errs) else Ok(json)
        }
    } catch (t: Throwable) {
        errs.add("Exception= ${t.message} ${t.stackTraceToString()}")
    }
}