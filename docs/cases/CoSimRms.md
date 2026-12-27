# Colorado 2020 Simulated Audits

## RMS optimization

Following  [Proposal: style-based sampling, a targeting rule, and optimal opportunistic sampling](https://github.com/nealmcb/auditcenter_analyze-private/blob/main/docs/modernization/sampling-and-targeting-proposal.md)

### Variance of Nmvrs for targeted Contests

Trials are sorted by total Nmvrs (targeted and non-targeted), for several values of error rate. 

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/sim2020.Linear.html" rel="NmvrVariance">![NmvrVariance](Corla20/sim2020.Linear.png)</a>

* There can be significant variance even for small error rates.
* Larger error rates have a big effect.
* Historical error rates are around .1% (1 in 1000)

There is some variance in Nmvrs even when the error rate is zero, due to the random sampling of cards:

<a href="https://johnlcaron.github.io/rlauxe/docs/cases/Corla20/NmvrsNoErrors.html" rel="NmvrsNoErrors">![NmvrsNoErrors](Corla20/NmvrsNoErrors.png)</a>

### Measured Risk for non-targeted Contests

Contests are sorted by measured risk over 10 trials, for several values of error rate.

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
