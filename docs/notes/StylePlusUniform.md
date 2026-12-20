12/19/2026

Ive been thinking about how to formulate the question. I'm nowhere near an expert on it, and I'm not entirely sure how you are doing the sampling, but I think it must be some variant of the following:

P1 is the set of all cards that contain contest C. A style-based sampling will give you a uniform sampling over P1. We can represent it as a specific sequence of cards S1 = 1 .. N1. We know how to calculate the risk limit r1 for C for any subsequence 1..n1, where n1 < N1.

P2 is a different population, lets say its all the cards in some specific county. We make a uniform sampling of it, represented as a sequence of cards S2 = 1..N2, and we know how to calculate r2 for C for any subsequence 1..n2, where n2 < N2.

The question is, how to combine r1 and r2 ?

If you let P3 be the subset of P2 whose cards contain the contest C, then P3 is a subset of P2, and if S3 is the cards in S2 that contain the contest C, than S3 is a uniform sample of P3.

In Stark's papers, each population is a "stratum". AFAICT, all papers deal only with the case that the strata are disjoint. In our case, they overlap.

SUITE used a "union of intersections of hypotheses" with a "combining function such as Fisher’s combining function", and the strata must be partitions.

ALPHA section 5.2 uses "Supermartingale-based tests of intersection hypotheses" and the strata are partitions that dont overlap. "ALPHA obviates the need to use a combining function across strata". "Stratified sampling—partitioning ballot cards into disjoint strata".
 ballot cards is P partitioned into K disjoint strata".

"SEQUENTIAL STRATIFIED INFERENCE FOR THE MEAN" has "To draw a stratified random sample, X is first partitioned into disjoint strata..."

Id like to ask Claude to search the literature about combining risk estimates from overlapping strata. But I think Philip could give us a fast and probably definitive answer.

If there is a way to do it, I think i
SWEETER has "In a stratified audit, the population oft would be a great improvement over pure style-based, single stratum risk estimation.

=======================================================================================
The code augments the existing targeted sample by raising the threshold for opportunistic contests of its choice in order to hit an average sample size. At least that's what I recall from the documentation I've shared before.

I think the critical thing from Philip's perspective would be that we only look at samples that match A threshold across the whole contest, and that threshold is set before the random seed is drawn. Of course we pick the largest threshold that applies across all the cards in the contest

=======================================================================================

Pc is the set of all cards in the state that contain contest 𝑐 ∈ C. A style-based sampling will give you a uniform sampling over Pc. We can represent it as a specific sequence of cards Sc = 1 .. Nc. We know how to calculate the risk limit r1 for c for any subsequence 1..n1, where n1 < Nc.

For "targeted" contests, samples come from the canonical sequence, in order, until the contest's risk limit is met.

For "opportunistic" contests, we are looking at the algorithm in "Stylish Risk-Limiting Audits in Practice", starting on page 5:

        4c:  Choose thresholds {𝑡𝑐 } 𝑐 ∈ C so that 𝑆𝑐 ballot cards containing contest 𝑐 have a sample number 𝑢𝑖 less than or equal to 𝑡𝑐 .
        4d: Retrieve any of the corresponding ballot cards that have not yet been audited and inspect them manually to generate MVRs.

Now im not sure which of these variants you intend:

Variant 1: before the seed is chosen, choose a "minimum sample size" M and a threshold T such that for each opportunistic contest, the number of samples with sample number 𝑢𝑖 less than or equal to T is greater than  M. Once the seed is drawn and the sample sequence Sc is set, you may choose from any of the samples with sample number 𝑢𝑖 less than or equal to T.

Variant 2: before the seed is chosen, for each opportunistic contest choose a "minimum sample size" Mc and a threshold Tc such that the number of samples that contain contest c with sample number 𝑢𝑖 less than or equal to Tc is greater than Mc. Once the seed is drawn and the sample sequence Sc is set, you may choose from any of the samples with sample number 𝑢𝑖 less than or equal to Tc.

(Or something else?)

Now the question is does this give a uniform sampling over Pc ?