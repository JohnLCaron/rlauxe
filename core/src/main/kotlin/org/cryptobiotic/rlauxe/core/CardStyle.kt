package org.cryptobiotic.rlauxe.core

import org.cryptobiotic.rlauxe.util.nfn
import java.util.BitSet

/* From SamplePopulations.md
 * CardStyle = the full and exact list of contests on a card.
 * card.exactContests = list of contests that are on this card = CardStyle = "we know exactly what contests are on this card".
 * card.possibleContests = list of contests that might be on this card.
 * Batch = "population batch" = a distinct container of cards, from which we can retreive named cards (even if its just by an index into a sorted list).
 * batch.possibleContests = list of contests that are in this batch.
 * batch.hasExactContests = true if all cards in the batch have a single known CardStyle = "we know exactly what contests are on each card".
 */
interface StyleIF {
    val county: String
    val id: Int
    val name: String
    fun countyId() = Pair(county, id)
    fun possibleContests(): IntArray // the set of contests that might be on any card in the batch
    fun hasExactContests(): Boolean // aka hasStyle: if all cards have exactly the contests in possibleContests()
    fun hasContest(contestId: Int): Boolean // "is in possibleContests()"
    fun contestIdSet(): Set<Int> = possibleContests().toList().toSet()
    fun ncards(): Int
    fun isPool(): Boolean

    // if you have these, then you're a CardPool
    //   fun votesAndUndervotes(contestId: Int): Vunder
}

data class CardStyle(
    override val county: String,
    override val name: String,
    override val id: Int,
    val possibleContests: IntArray,      // the list of possible contests.
    val hasExactContests: Boolean,       // aka hasStyle: if all cards have exactly the contests in possibleContests;
) : StyleIF {
    val maxId = possibleContests.maxOrNull() ?: 1
    val bitset: BitSet
    var ncards = 0  // optional

    init {
        bitset = BitSet(maxId)
        possibleContests.forEach { bitset.set(it) }
    }

    constructor(county:String, id: Int, contestIds: Set<Int>, hasExactContests: Boolean):
            this(county, "style$id", id, contestIds.toList().sorted().toIntArray(), hasExactContests)

    override fun isPool() = false
    override fun ncards() = ncards
    fun setNcards(ncards:Int): CardStyle {
        this.ncards = ncards
        return this
    }

    override fun countyId() = Pair(county, id)
    override fun hasExactContests() = hasExactContests
    override fun hasContest(contestId: Int) = bitset.get(contestId) // optimize bottleneck
    override fun possibleContests() = possibleContests

    fun show(): String {
        return "${nfn(id, 3)} ${nfn(ncards, 5)} ${possibleContests.contentToString()}"
    }

    override fun toString(): String {
        val sortedContests = possibleContests.toList().sorted()
        return "CardStyle(county=$county, name=$name, id=$id, ncards= $ncards, contests=${sortedContests} exact=$hasExactContests"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CardStyle

        if (id != other.id) return false
        if (hasExactContests != other.hasExactContests) return false
        if (county != other.county) return false
        if (name != other.name) return false
        if (!possibleContests.contentEquals(other.possibleContests)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + hasExactContests.hashCode()
        result = 31 * result + county.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + possibleContests.contentHashCode()
        return result
    }

    companion object {
        // dont use these names for other batches
        val phantoms = "_phantoms"
        val dummy = "_dummy"

        //  assumes cvrsContainUndervotes, use regular batch if not.
        val fromCvrStyle = CardStyleFromCvr()
        val phantomStyle = CardStyle("", phantoms, -2, intArrayOf(), true)
        val dummyStyle = CardStyle("", dummy, -3, intArrayOf(), true) // temporary place holder

        // card must contain votes if fromCvrStyle or phantomStyle
        fun useVotes(styleId: Int): Boolean = styleId == -1 ||  styleId == -2

        fun from(county: String, id: Int, contests: Set<Int>) = CardStyle(county,
            "cardStyle$id", id, contests.toList().sorted().toIntArray(), true)
    }
}

class CardStyleFromCvr: StyleIF {
    override val county = ""
    override val id = -1
    override val name = "CardStyleFromCvr"

    override fun possibleContests(): IntArray {
        TODO("Not yet implemented")
    }

    override fun hasExactContests() = true

    override fun hasContest(contestId: Int): Boolean {
        TODO("Not yet implemented")
    }

    override fun ncards() = 0
    override fun isPool() = false

}

    /*
    timeConsistentSampling with CardStyle.hasContest using
        IntArray.contains:
            ncards = 4982786, included = 142470869 that took 106.1 s= 0.021296118276000614 ms/card
        BitSet.get:
            ncards = 4982786, included = 142470869 that took 46.50 s= 0.009329921052198509 ms/card
            ncards = 4982786, included = 142470869 that took 46.50 s= 0.009330523125014801 ms/card


    why so much more than
        timeReadProto (100000):  ncards = 4982747, took 16.35 s = 0.003279917683960273 ms/card
        time to read all cards = 16.343 secs
    ?

    remove everything but the card iterator:

    2026-05-16 07:44:04.825 INFO  using cardsProtoFile at /home/stormy/rla/cases/corla/consistent/audit/cards.proto
        ncards = 4982786, included = 0 that took 20.36 s= 0.004084060603846924 ms/card

    is it becazuse we have 723 contest, so need 723/64 = 12 longs
    instead of fitting into one word ?? sems unlikely but...

    use idxToId = Map<Int, Int>
        ncards = 4982786, included = 142470869 that took 96.04 s= 0.01927255154044344 ms/card
    use Set<Id>
        ncards = 4982786, included = 142470869 that took 98.93 s= 0.019853752499103913 ms/card
    use ByteArray[maxId]
        ncards = 4982786, included = 142470869 that took 43.04 s= 0.00863553040407515 ms/card (Bitset has 46)
        ncards = 4982786, included = 142470869 that took 46.38 s= 0.009306640903301888 ms/card

    run actual sampling from viewer using BitSet:

    2026-05-16 08:01:30,074 [    100360] INFO  ConsistentSampling -  consistentSampling read 3879127 and chose 22405 cards; took 52.23 s

    (was 2026-05-16 06:27:56,359 [  47226432] INFO  ConsistentSampling -  consistentSampling read 3690306 and chose 22417 cards; took 83.60 s)

    would like to find another factor of 2....
     */


