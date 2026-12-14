# Colorado Statewide election by Counties 2020 General
_last updated 12/14/2026_

* 4,125,823 cards cast in 63 Counties.
* 663 contests
     * 93 uncontested
     * 6 have margin < .005
     * 34 have population < 10 
     * 5 have sample size > 50% of population
= 525 auditable contests

* Gunnison was left out of the audit, we added it back in from their CVRs  
* no IRV
* Corla targeted 66 contests, and sampled 8162 ballot cards over two rounds.
* risk limit =  4%

Also see [Corla 2020 Notes](../notes/Corla2020notes.md)


## CVRS were taken from votedatabase.com

* missing San Juan county entirely
* there are two counties (Monroe and Roosevelt) from some other state
* Baca has a copy of Huerfano's cvrs instead of Baca's cvrs.
* Garfield apparently has Clear Vote CVR export (added code to read this)
* Las Animas only has 106 cards out of ~8000
* La Plata was missing the last 5 contest headers (fixed in our copy of votedatabase)

See [more details here](notes/Corla2020notes.md)

## Missing CVRs

We put Baca and Las Animas into OneAudit Pools. Each set of redacted ballots in a county also were put into One Audit Pools by county. All of the pools are small enough so as to not have a significant effect.

## Corla Fragmented Contests

Corla wants to pick a contest in each county to target and audit. When there is no suitable contest, Corla fragments a statewide contest by pretending that the ballots in the county belong to a seperate contest. This happened in 2020 6? times. In order to compare to Corla, we left the fragmented contests in.


## Comparing Corla Uniform sampling and Rlauxe Style-Based sampling

### Incremental Costs of including close contests

Contests are sorted by descending margin (larger margins are on the left), then an estimate is made of the Rlauxe sample size for the first N contests, assuming no errors are found. There is only one data point for the Corla sampling, shown at the crossing of the red lines:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/Corla2020Marginal.Linear.html" rel="Marginal">![Marginal](Corla20/Corla2020Marginal.Linear.png)</a>

* The contests are added to the audit 50 at a time, then 10 at a time over 400 and 5 at a time over 500.
* The steep rise at the end shows how a small number of close contests sharply increase the samples needed.
* Corla has a single point shown in red.
* Not showing the average or variance here, just one example audit with simulated cvrs.


### Opportunistic Auditing

Style-based auditing doesnt get as much opportunistic risk reduction as uniform sampling when the number of targeted contests is small. Here is a cumulative distribution of risk limits comparing Uniform and Style-Based samples when just the Corla contests are targeted:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/Targeted.html" rel="Corla20Targeted">![Corla20Targeted](Corla20/Targeted.png)</a>

* lower is better
* There are 66 targeted contests for both, out of 520 auditable contests.
* Corla has around 54% of contests below the risk limit of 4%, while Rlauxe has 34%.

However once the number of targeted contests becomes larger, rlauxe does almost as well as Corla. Here, Rlauxe targets both Corla contests and "important" contest, for a total of 233 contests:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/TargetImportant.html" rel="TargetImportant">![TargetImportant](Corla20/TargetImportant.png)</a>

* Rlauxe uses 6218 samples vs 8162 samples for Corla.
* Both Rlauxe and Corla now have around 52% of the contests (355 contests, about 122 more than targeted) below the risk threshold.

If you want to maximize the number of contests that are below the risk limit, then just choose the first N contests with the highest margins, until the number of samples needed is comparable to what Corla uses. 

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/MatchSamples.html" rel="MatchSamples">![MatchSamples](Corla20/MatchSamples.png)</a>

* Rlauxe now has around 72% of the contests (479 contests) below risk, all targeted.

For completeness, here's the first round of targeting all contests:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/All.html" rel="All">![All](Corla20/All.png)</a>

* Rlauxe now has around 77% of the contests (515 contests) below risk, all targeted. 

Style based sampling doesnt have much opportunistic risk reduction with a small number of target contests, or when most targets are targeted. In the middle there is opportunistic risk reduction comperable to Corla at the same number of samples, no doubt highly dependent on each election's ballot layouts.

The advantage of style based sampling is that you choose exactly which contests to target. If the sample sizes are too large, you have the option of relaxing the risk limit on a contest-by-contest basis. Choosing contests by their margin is really a wrong way to do it. Measuring success with risk distributions like the first three shown here will miss the close contests. Better to see what it will cost and decide if you are willing to pay it. The first "Incremental Costs" plot above summarizes this point.

### Other Colorado Elections

The 2020 General Election is the only dataset we have reasonably complete CVRs.

Other election years are still being studied, here are rough notes for them:

* [Colorado 2024 Statewide Election](../cases/CorlaCounty2024.md)
* [Colorado 2026 Primary Election](../cases/CorlaCounty2026P.md)
* [Colorado 2026 General Election](../cases/Corla2026.md)

