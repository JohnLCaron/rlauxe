package org.cryptobiotic.rlauxe.persist.bin

import org.cryptobiotic.rlauxe.core.*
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
    override fun isPhantom() = style is PhantomStyle
    override fun inPool() = style.isPool()
    override fun style() = style

}

// reading from file: style list is in the same order when writing; max Short.MAX_VALUE styles
class FastSamplingCardIterator(inputFile: String, val styles: List<StyleIF>, bufferSize: Int): CloseableIterator<SamplingCardIF> {
    val styleMap = styles.associateBy { it. id }
    val binputStream = BufferedInputStream( FileInputStream(inputFile), bufferSize)
    val dos = DataInputStream(binputStream)

    var nextCard: FastSamplingCard? = null
    var count = 0

    override fun next() = nextCard!!

    override fun hasNext(): Boolean {
        val prn = dos.readLong()
        val styleId = dos.readInt()
        if (styleId == Int.MIN_VALUE) {
            nextCard = null
            return false
        }
        val style = if (styleId < 0) PhantomStyle(-styleId) else styleMap[styleId]!!
        nextCard = FastSamplingCard(prn, style)
        return true
    }

    override fun close() {
        dos.close()
        binputStream.close()
    }
}

data class PhantomStyle(val contestId: Int): StyleIF {
    override val county = ""
    override val id = -contestId
    override val name = "PhantomForContest$contestId"
    override fun possibleContests() = intArrayOf(contestId)
    override fun hasExactContests() = true
    override fun hasContest(contestId: Int) = (contestId == this.contestId)
    override fun ncards() = -1
    override fun isPool() = false
}

// this requires that the style list is in the same order when reading, since we are storing the index into that list.
// prns are full 8 bytes, and could conside using ByteString(8)
// 10 bytes = long(8) and short(2); \
// using negetives for phantoms, so only have 32K style indices. use int(4) ids rather than index?
// could use varint encoding: we need minimum in-memory size.
fun writeFastSamplingCards(cards: CloseableIterator<AuditableCard>, styles: List<StyleIF>, filenameOut: String, limit: Int? = null): Int {
    val styleMap = styles.associateBy { it.id }

    val outputStream: OutputStream = FileOutputStream(filenameOut)
    var count = 0

    DataOutputStream(outputStream).use { dos ->
        while (cards.hasNext() && (limit == null || count < limit)) {
            val card = cards.next()
            dos.writeLong(card.prn()) // 8 bytes; might switch to normalized bytearray, see electionguard ByteString(8)
            if (card.phantom && (card.styleId < 0)) { // card.styleId = phantomStyle.id = -2; TODO dont need this check
                dos.writeInt(-card.contestIds[0]) // phantom has a single contest
            } else {
                if (styleMap[card.styleId] == null)
                    throw RuntimeException("No styles for ${card.county}, ${styleMap[card.styleId]}")
                dos.writeInt(card.styleId)  // 4 bytes
            }
            count++
        }
        // EOF
        dos.writeLong(0L)
        dos.writeInt(Int.MIN_VALUE)
    }
    outputStream.close() // probably dos closes it
    cards.close()

    return count
}