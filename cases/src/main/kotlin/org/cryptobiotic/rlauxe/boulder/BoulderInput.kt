package org.cryptobiotic.rlauxe.boulder

import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.cvr.CorlaCountyCvrsIF
import org.cryptobiotic.rlauxe.co.cvr.RedactionBoulder
import org.cryptobiotic.rlauxe.co.cvr.readCountyCvrs

// BoulderInput also has the BoulderStatementOfVotes
interface BoulderInput : CountyInput {
    override val countyName: String
        get() = "Boulder"

    val sovoSource: String
    fun hasABgroups() = false

    fun sovo(): BoulderStatementOfVotes {
        return readBoulderSOV(this.sovoSource, this.electionName)
    }

    override fun readCorlaCvrs(): CorlaCountyCvrsIF {
        return readCountyCvrs(cvrsSource, redaction = RedactionBoulder())
    }

}