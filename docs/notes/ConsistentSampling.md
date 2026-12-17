# Consistent Sampling
12/17/2026

1. Rivest's paper is about "Consistent Sampling with Replacement" (as distinguished from "Consistent Sampling without replacement".)

2. I am using "without replacement" because its slightly more efficient. (Footnote: Perhaps there was a lot of interest in "with replacement" because thats what the Kaplon-Markov risk test called for, but more recent papers eg from Philip use risk tests "without replacement".

3. On page 2, section 1.2 of Rivest paper is the explanation of assigning a ticket to each "item" aka a ballot card. A ticket is just a random number.

Then he says "To draw a sample from I (the set of items) without replacement, we draw them in order of increasing ticket number.

The rest of the paper explains how to do it with replacement, which we are not using.

To summarize the sampling algorithm:

1. assign a random number to all cards that contain a contest.
2. sort the cards by the random number. this sorted list is what I call the "canonical sequence".
3. To sample N cards for the contest, choose the first N in the list.

4. The only real complication is to do a single sampling for more than one contest at the same time. That way, when multiple wanted contests are on the same ballot, we can audit them all with that single ballot. You would lose most of that if you did independent samplings for each contest.

Most RLA papers tend to simplify things by working with one contest only. (The Copilot comparison between SHANGRLA and Rlauxe claims "- **SHANGRLA**: Basic sample-by-index utility; no explicit multi-contest consistent sampling", but Im not sure if thats true. The Stylish paper says "An open-source Python implementation of the method is available at https://github.com/pbstark/SHANGRLA/tree/main/shangrla." Howver I do remember looking for code in SHANGRLA and not finding it). 

The paper "Stylish Risk-Limiting Audits in Practice" 
describes in detail how to do multi-contest audits. Starting halfway down p 5, the algorithm is described, which I excerpt from:

3c: Assign independent uniform pseudo-random numbers to CVRs that contain one
or more contests under audit. Let 𝑢𝑖 denote the number assigned to CVR 𝑖.

4a:  
Pick the (cumulative) sample sizes {𝑆𝑐 } for 𝑐 ∈ C to attain by the end of this round of sampling. 

**The desired sampling fraction 𝑓_c := 𝑆𝑐 /𝑁𝑐 for contest 𝑐 is the sampling probability for each card that contains contest 𝑘, 
treating cards already in the sample as having sampling probability 1. The probability 𝑝𝑖 that previously unsampled card 𝑖 is sampled in the next round is
the largest of those probabilities: 𝑝𝑖 := max𝑐∈ C∩C𝑖 𝑓𝑐 , where C𝑖 denotes the contests on card 𝑖.**

**4b: Estimate the total sample size to be Sum(𝑝𝑖), where the sum is across all cards except phantom cards.**

4c:  Choose thresholds {𝑡𝑐 } 𝑐∈ C so that 𝑆𝑐 ballot cards containing contest 𝑐 have a sample number 𝑢𝑖 less than or equal to 𝑡𝑐 .

4d: Retrieve any of the corresponding ballot cards that have not yet been audited and inspect them manually to generate MVRs.


**Note: I dont understand what the section in bold is needed for; it appears to be superfluous?**

I distilled the multicontest sampling as follows:

1. assign a random number to all cards.
2. sort the cards by the random number. this sorted list is called the "canonical sequence". 
3. For each contest, the ordered sublist of all cards that contain that contest is the "contest's canonical sequence".
4. For each contest, decide if you want to audit it, and how many samples you need = Sc. 
5. Examine the canonical sequence in order. If the card contains any contest that needs more samples, then add the card to the sample list, and decrement the contests' needMore counter.
6. Iterate until all contests have enough samples. 
7. For all non-targeted contests, as you examine the sorted cards, keep track of the cards selected for auditing. As long as the contest's canonical sequence is unbroken, those cards may be used to measure the "opportunistic risk" for non-targeted contest. As soon as a card that is in the canonical sequence is not chosen for the sample, the contest's sequence is broken, and no further cards are used to measure the risk level for that contest.




