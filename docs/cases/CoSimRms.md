# Colorado 2020 Simulated Audits
12/31/2026

## RMS optimization

Following  [Proposal: style-based sampling, a targeting rule, and optimal opportunistic sampling](https://github.com/nealmcb/auditcenter_analyze-private/blob/main/docs/modernization/sampling-and-targeting-proposal.md)

We use the Colordo 2020 General election results because we have most of the Cvrs for it. We take the county vote subtotals
and the distribution of county styles from the real election and create simulated elections. In the simulations, we use the 
proposed algorithm (linked above) to choose which contests to sample, their risk limits, and optimal sample sizes for 
the non-targeted contests to minimize the RMS measure of non-targeted risk.

### Variance of Nmvrs for targeted Contests

Here we show the variance of simulated election audits vs the error rate. 

We run 100 trial simulation at each error rate, and show total Nmvrs needed (targeted and non-targeted) as a cumulative distribution: 

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/sim2020.Linear.html" rel="NmvrVariance">![NmvrVariance](Corla20/sim2020.Linear.png)</a>

* There can be significant variance even for small error rates.
* Larger error rates have a big effect.
* Historical error rates are around .1% (1 in 1000)

Note there is some variance in Nmvrs even when the error rate is zero, due to the random sampling of cards:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/NmvrsNoErrors.html" rel="NmvrsNoErrors">![NmvrsNoErrors](Corla20/NmvrsNoErrors.png)</a>

### Measured Risk for non-targeted Contests

Here we show the achieved risks (average over 10 trials) for non-targeted contests for a subset of the error rates:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/risk.scatter.LogLinear.html" rel="RiskScatter">![RiskScatter](Corla20/risk.scatter.LogLinear.png)</a>

* Out of 352 contests, 300 are under 25%, 200 are under 10%, 150 are under 4%.
* Theres not a huge difference as the error rates increase.
* The measurement of risk stops if the risk goes below 4%.

| error   | rms risk  | 
|---------|-----------|
|   0.00%|  0.1890 | 
|   0.025%|  0.1892 | 
|   0.05%|  0.1906 |  
|   0.01%|  0.1939 |  
|   0.02%|  0.2009 | 
|   0.03%|  0.2040 | 
|   0.04%|  0.2058 | 
|   0.05%|  0.2156 | 

### Effects of opportunistic sampling

Opportunistic samples are the extra samples one gets for a contest because the contest is included on a ballot that another contest wants.

For a single randomly chosen simulation, here is a typical set of opportunistic samples for the 353 non-targeted contests (bin width is 1):

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/oppNmvrs.html" rel="oppNmvrs">![oppNmvrs](Corla20/oppNmvrs.png)</a>

* 129 contests out of 353 non-targeted contests have some opportunistic risk reduction.

The same simulation, showing only values greater than zero (bin width is 2):

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/oppNmvrsNZ.html" rel="oppNmvrsNZ">![oppNmvrsNZ](Corla20/oppNmvrsNZ.png)</a>

The effect of the extra mvrs depends on the margin of the contest. Here we show the reduction of risk due to the opportunistic samples (bin width 0.5%):

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/oppRisk.html" rel="oppRisk">![oppRisk](Corla20/oppRisk.png)</a>

* 68 contests have risk reduction between 0 and .25%. The largest risk reduction is 13%.

### Sample Distributions for Corla vs Rlauxe 

Currently rlauxe uses the error rate to flip a random vote on each contest, on average one out of 1/errorRate cards. When there are only two candidates, this distributes the errors equally to each type of error. When there are more than two candidates, then the distribution is uneven. We will switch to using separate rates for each error type. 

Simulated distributions at several values of the error rate:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/corla/distribution0.05.html" rel="distribution0.05">![distribution0.05](Corla20/distribution0.05.png)</a>

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/corla/distribution0.10.html" rel="distribution0.10">![distribution0.10](Corla20/distribution0.10.png)</a>

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/corla/distribution0.15.html" rel="distribution0.15">![distribution0.15](Corla20/distribution0.15.png)</a>

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/corla/distribution0.20.html" rel="distribution0.20">![distribution0.20](Corla20/distribution0.20.png)</a>

* At .5% error rate, corla does better than rlauxe. At .1% error rate, corla does better than rlauxe when the margin is 1% or more.
* At .1% error rate with margins < 1%, rlauxe does better in the last 10% of the distribution 
* At .15% error rate with margins > 1%, rlauxe and corla are approximately equal.
* At .15% error rate with margins < 1%, rlauxe does much better in the last 10% of the distribution 
* At .2% error rate with margins > 2%, corla does somewhat better. 
* At .2% error rate with margins < 2%, corla does better in the middle of the distribution, and rlauxe is much better in the last 80-90%. 

Corla bets 97% of its earnings on each round. This aggresive bet works well when the errors are small, say less than 1/1000. Because its fixed, it cant respond when the error rate is high.

Rlauxe adapts its bet as error are encountered, and so avoids the worst case explosions of small margins and larger error rates. 

A nice feature of the betting martingale risk function is that you are free to adjust your bet for each sample, as long as you only use the information from the previous samples. It might be possible to create variants of the betting strategies that can do better. TBI.

