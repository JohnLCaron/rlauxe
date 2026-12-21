# Verification
_last changed 12/21/2026_

# Pre Audit verify Contests 

## ContestInfo correctly formed (preAuditContestCheck)

````
enum class SocialChoiceFunction { PLURALITY, APPROVAL, SUPERMAJORITY, IRV }
data class ContestInfo(
    val name: String,
    val id: Int,
    val candidateNames: Map<String, Int>, // candidate name -> candidate id
    val choiceFunction: SocialChoiceFunction,
    val nwinners: Int = 1,              // max number of winners; for Dhondt == nseats; for RUNOFF, may be 1 or 2
    val voteForN: Int = nwinners,       // how many votes can a user cast in this contest?
    val minFraction: Double? = null,    // used in threshold, dhondt, runoff
)
````

1. over all contests, verify that the contest names and ids are unique.
2. for each contest, verify that candidate names and candidate ids are unique.

## Contest correctly formed (preAuditContestCheck and Contest constructor)

````

class Contest(
    val info: ContestInfo,
    voteInput: Map<Int, Int>,   // candidateId -> nvotes;  sum is nvotes or V_c
    val Nc: Int,               // trusted maximum ballots/cards that contain this contest
    val Ncast: Int,            // number of cast ballots containing this Contest, including undervotes
) {
    val votes: Map<Int, Int>  // candidateId -> nvotes; zero vote candidates have been added; sorted by nvotes
}
    
class IrvContest(
    val info: ContestInfo,
    val winners: List<Int>, // currently only one winner is allowed
    val Nc: Int,
    val Ncast: Int,
    val undervotes: Int,
)

class DhondtContest(
    info: ContestInfo,
    voteInput: Map<Int, Int>,   // partyId -> nvotes;  sum is nvotes or V_c
    Nc: Int,                    // trusted maximum ballots/cards that contain this contest
    Ncast: Int,                 // number of cast ballots containing this Contest, including undervotes
    val parties: List<DhondtParty>, // the parties one for each "candidate"
    val sortedScores: List<DhondtCandidateScore>,
    val assorters: List<AssorterIF>,
    thresholdOverride: Set<Int>? = null, // // set when non standard: partyIds below threshold
): Contest(info, voteInput, Nc, Ncast)

````

1. verify that the candidateIds match whats in the ContestInfo
2. verify that the candidateIds are unique
3.1 if (not DhondtContest) verify that nwinners == min(ncandidates, info.nwinners)
3.2 if (DhondtContest) verify that ncandidates = nparties
4. if non-IRV, verify that the winners have more votes than the losers (margins > 0 for all assertions)
5. if non-IRV, check that the top nwinners are in the list of winners

# After the seed is chosen

## AuditableCard verification (VerifyContests.verifyManifest)

````
data class AuditableCard (
    val id: String, // enough info to find the card for a manual audit.
    val county: String, // the county that the card belons to.
    val location: String, // enough info to find the card for a manual audit.
    val index: Int,  // index into the original, canonical list of cards, aka manifest index
    val prn: Long,   // psuedo random number
    val phantom: Boolean,
    val styleId: Int, // must have a styleId; if its in a pool, then must be the pool id
    val votes: Map<Int, IntArray>?, // contstId -> candidates voted for; null when theres no cvr; empty for undervote
    val poolId: Int?, // must be set if its from a OneAudit CardPool; if not OneAudit, ok to set anyway for visibility
) {
    var style: StyleIF? // must be set when auditing
    fun styleId() = Pair(county, styleId)
}

````

1. Check that all card (county,id) and indices are unique, and the card prns are in ascending order
2. Given the seed and the PRNG, check that the PRNs are correct and are assigned sequentially by index.
4. Check that the count of phantom cards containing a contest = Contest.Nc - Contest.Ncast.

## Cvr verification

````
data class Cvr(
    val id: String, // ballot identifier
    val votes: Map<Int, IntArray>, // contest -> list of candidates voted for; for IRV, ranked first to last
    val phantom: Boolean = false,
    val poolId: Int? = null,
)
````

1. Check that each CVR has a corresponding AuditableCard, where id = location

For non-IRV contests:

2. CLCA: tabulate the cvrs and check totals agree with Contest votes
3. OneAudit: tabulate the cvrs and the pool votes and check totals agree with Contest votes

For IRV contests:

4. CLCA: tabulate the cvrs and check VoteConsolidations agree with RaireContest
5. Polling and OneAudit not currently possible

## AuditRound verification

For each audit round, for each contest, verify that the cards selected for auditing have the smallest PRN.

1. if !hasStyle the cards are selected using UniformSampling.
2. if hasStyle the cards are selected using ConsistentSampling.







