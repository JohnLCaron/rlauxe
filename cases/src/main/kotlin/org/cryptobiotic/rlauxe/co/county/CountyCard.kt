package org.cryptobiotic.rlauxe.co.county

import org.cryptobiotic.rlauxe.co.cvr.ContestVotes

data class CountyCard (
   val imprintedId: String,
   val location: String,
   val style: String, // must have a style name or "missing"
   val votes: List<ContestVotes>, // contest -> votedFor
   val poolName: String?, // must be set if its from a OneAudit CardPool
)