package org.cryptobiotic.rlauxe.persist.bin

import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.workflow.*
import org.cryptobiotic.rlauxe.util.CloseableIterator
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream

// TODO. If the pools were included in the styles, the fastCards would have access to them.
//  Could allow Estimate to use fastCards?? And more quickly estimate the variance.

data class FastSamplingCard(val prn : Long, val style: StyleIF) : SamplingCardIF {
    override fun prn() = prn
    override fun hasContest(contestId: Int) = style.hasContest( contestId)
}

// reading from file: style list is in the same order when writing; max Short.MAX_VALUE styles
class FastSamplingCardIterator(inputFile: String, val styles: List<StyleIF>, bufferSize: Int): CloseableIterator<SamplingCardIF> {
    val binputStream = BufferedInputStream( FileInputStream(inputFile), bufferSize)
    val dos = DataInputStream(binputStream)

    var nextCard: FastSamplingCard? = null
    var count = 0

    override fun next() = nextCard!!

    override fun hasNext(): Boolean {
        val prn = dos.readLong()
        val styleIdx = dos.readShort()
        if (styleIdx == Short.MIN_VALUE) {
            nextCard = null
            return false
        }
        val style = if (styleIdx < 0) PhantomStyle(-styleIdx.toInt()) else styles[styleIdx.toInt()]
        nextCard = FastSamplingCard(prn, style)
        return true
    }

    override fun close() {
        dos.close()
        binputStream.close()
    }
}

data class PhantomStyle(val contestId: Int): StyleIF {
    // override fun county() = ""
    override fun name() = "PhantomForContest$contestId"
    override fun id() = Pair("", -contestId)
    override fun possibleContests() = intArrayOf(contestId)
    override fun hasExactContests() = true
    override fun hasContest(contestId: Int) = (contestId == this.contestId)
    override fun ncards() = -1
}

// this requires that the style list is in the same order when reading, since we are storing the index into that list.
// prns are full 8 bytes, and could conside using ByteString(8)
// 10 bytes = long(8) and short(2); \
// using negetives for phantoms, so only have 32K style indices. use int(4) ids rather than index?
// could use varint encoding: we need minimum in-memory size.
fun writeFastSamplingCards(cards: CloseableIterator<AuditableCard>, styles: List<StyleIF>, filenameOut: String, limit: Int? = null): Int {
    val stylePairs: List<Pair<String, Int>> = styles.map { it.id() }
    val styleMap: Map<Pair<String, Int>, Int> = stylePairs.mapIndexed { idx, pair -> Pair(pair, idx) }.toMap()

    val outputStream: OutputStream = FileOutputStream(filenameOut)
    var count = 0

    DataOutputStream(outputStream).use { dos ->
        while (cards.hasNext() && (limit == null || count < limit)) {
            val card = cards.next()
            dos.writeLong(card.prn()) // 8 bytes; might switch to normalized bytearray, see electionguard ByteString(8)
            if (card.phantom && (card.styleId < 0)) { // card.styleId = phantomStyle.id = -2; TODO dont need this check
                dos.writeShort(-card.contestIds[0]) // phantom has a single contest
            } else {
                if (styleMap[Pair(card.county, card.styleId)] == null)
                    throw RuntimeException("No styles for card.county, card.styleId")
                dos.writeShort(styleMap[card.styleId()]!! )  // 2 bytes
            }
            count++
        }
        // EOF
        dos.writeLong(0L)
        dos.writeShort(Short.MIN_VALUE.toInt())
    }
    outputStream.close() // probably dos closes it
    cards.close()

    return count
}