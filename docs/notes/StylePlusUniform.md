12/19/2026

Ive been thinking about how to formulate the question. I'm nowhere near an expert on it, and I'm not entirely sure how you are doing the sampling, but I think it must be some variant of the following:

P1 is the set of all cards that contain contest C. A style-based sampling will give you a uniform sampling over P1. We can represent it as a specific sequence of cards S1 = 1 .. N1. We know how to calculate the risk limit r1 for C for any subsequence 1..n1, where n1 < N1.

P2 is a different population, lets say its all the cards in some specific county. We make a uniform sampling of it, represented as a sequence of cards S2 = 1..N2, and we know how to calculate r2 for C for any subsequence 1..n2, where n2 < N2.

The question is, how to combine r1 and r2 ?

If you let P3 be the subset of P2 whose cards contain the contest C, then P3 is a subset of P2, and if S3 is the cards in S2 that contain the contest C, than S3 is a uniform sample of P3.

In Stark's papers, each population is a "stratum". AFAICT, all papers deal only with the case that the strata are disjoint. In our case, they overlap.

SUITE used a "union of intersections of hypotheses" with a "combining function such as Fisher’s combining function", and the strata must be partitions.

ALPHA section 5.2 uses "Supermartingale-based tests of intersection hypotheses" and the strata are partitions that dont overlap. "ALPHA obviates the need to use a combining function across strata". "Stratified sampling—partitioning ballot cards into disjoint strata".

SWEETER has "In a stratified audit, the population of ballot cards is P partitioned into K disjoint strata".

"SEQUENTIAL STRATIFIED INFERENCE FOR THE MEAN" has "To draw a stratified random sample, X is first partitioned into disjoint strata..."

Id like to ask Claude to search the literature about combining risk estimates from overlapping strata. But I think Philip could give us a fast and probably definitive answer.

If there is a way to do it, I think it would be a great improvement over pure style-based, single stratum risk estimation.