# Notes on 2026 General Election

11/25/2026

## Proposed Rules (strawman) Draft 2

"The guiding principle of Colorado’s elections and audits should be to ensure that the public has access to enough
information to assess whether election outcomes are trustworthy."

From Phillips Stark's letter to Legislative Audit Committee, 17 February 2026

1. Selection of target contests to audit

"The contests to audit should not be selected at the discretion of the Secretary of State or any other entity–the selection itself can be politicized or could be used to hide problems. Nor should contests be selected on the basis of expected workload, or small-margin contests will never be audited, even though they are most susceptible to outcome-changing errors or problems."

1.1 These contests are automatically targeted:

* Every statewide contest
* Every legislative contest
* Every regional contest
* Every judicial district contest

1.2 Sample limit

1.2.1 The number of samples needed for the first audit round for the automatic targets is limited to the sample limit (= 10,000?). After the seed is generated, the number of samples needed for all the automatic targeted contests in the absence of discrepencies is calculated. If it exceeds the sample limit, the risk limits are adjusted to make the number of samples needed less than or equal to the sample limit, using the following algorithm:

1.2.2 The contest margin is defined to be (winner - loser votes) / contest population. When there is more than one winner, then margin is (last winner - first loser votes) / contest population. If it is a IRV or STV then **figure this out and add**.

1.2.3 Contests under a margin of .5% are excluded from the audit.

1.2.4 Contests under a margin of 2% have their risk limits raised uniformly in proportion to the inverse of their margin. To do so, a factor F is used. The risk adjustment for each contest = .03 * F * (.02 / contest margin ). Using that risk limit, the number of cards needed is estimated for each contest and added together. The process is repeated by increasing F until the estimated samples is less than the sample limit.

1.3 County added contests

1.3.1 Counties can add any contests they want to the audit if the contest is contained in their county.
1.3.2 Multi-county contests can be added if all the counties that the contest is present in agree.
1.3.3 Counties can choose what risk limit they want to use based on the estimated sample size for their chosen contests.

2. Trustworthy inputs

2.1 Each county shall publish, for each contest, a reliable maximum number of valid cards that contain that contest.

"It is far better to use physical inventories, SCORE, and other administrative records to get upper bounds on the number of cards cast in each contest without relying on the voting system."

2.2 Unaccounted-for ballot cards

"Colorado should also confirm that its RLA software properly accounts for unaccounted-for ballot cards (cards that are not in the ballot manifest)"

3. Audit sampling method

"The science and engineering of RLAs has advanced considerably in the 15 or so years since CORLA was written. Colorado should move from sampling all ballot cards using equal probabilities to style-based sampling, which generally reduces sample sizes and makes it practical to audit small contests."

3.1 The state will use style-based consistent sampling as described in "Stylish Risk-Limiting Audits in Practice",
Amanda K. Glazer, Jacob V. Spertus, Philip B. Stark, https://arxiv.org/abs/2309.09081v1, with consultation on the implementation from Philip Stark and other technical experts.

4. Publication of public data 

4.1 before the seed is drawn

4.1.1 Each county shall publish a manifest listing every valid card identifier that allows matching to the CVR. 

4.1.2 The state shall publish properly redacted CVRs for all counties, for use in public verification.
4.1.2 The state shall publish properly redacted CVRs for all counties, for use in public verification.

4.2 After the audit

4.2.1 The state shall publish the measured risk levels for all contests.

4.2.2 Each county shall publish, for each county card style, the number of valid cards that use that style. This may be added to the ballot manifest or published separately.

5. MVR/CVR discrepencies

5.1 After a county uploads their MVR comparisons, the state checks for discrepancies with the CVR. All discrepancies plus randomly chosen cards to make 10 cards in total are immediately sent back to the county. The county reaudits those ballots with a different team (if possible) and returns the results to the state. The discrepancy is confirmed if it also shows up on the re-audit, otherwise it is cured.

5.2 When uncured discrepancies force additional rounds, the samples needed may become unfeasible or impossible. This may happen due to errors in the scanning and auditing, or to deliberate manipulation. The SOS must refer those contests to a recount.

### Notes on observer app

Observer/Coordinater app

1/2/3. Coordinator: upload morgan 2020 manifest from auditcenter, CVRs from votedatabase. has 5 redacted ballots (empty votes). Recognized from not being in the manifest?
4.Targets: choose Morgan. Pattern: voted for Prohibition party candidates for Pres. (5 ballots) Copy to Clipboard:
````
Targeted list 1 for Morgan County
5 ballots, sent 2026-11-10 (targeted ballots, not part of the RLA sample)
Extract 31c3bf3560f3; record 03ba6528f8d3670e

#  Imprinted ID  Tabulator  Batch  Position  Storage location  Ballot type
1  102-59-6      102        59     6         Box 2
2  102-181-8     102        181    8         Box 6
3  102-181-15    102        181    15        Box 6
4  102-311-30    102        311    30        Box 11
5  102-316-20    102        316    20        Box 11
````
10.Apparently I go to step 10 now,  make an observer, open ;copy link to an incognito chrome window.
Re: "Keep this screen out of sight..." 
**Im not sure an observer should have access to the right answer. They could subtly communicate to the reader.**
After observer did all 5 ballots, there didnt seem to be an "exit", or "all done, stop" button.

(Back to step 5)
5.Data Map: dont understand much of whats being reported here
6.Coordinator: Lots of things I dont understand. Next step for Morgan: County pull list.
   **I would be much happier using the county pull list at this point, and checking the "prediction from the seed" later, because of the possibility that a single manifest error in any county would make the prediction wrong**
   "RLA sample path" seems to be done; I think "Fetch" was already done. Under "counties", Morgan is there with 2 open flags ("changed after roll"). So this implies that the manifest and CVRS are uploaded before the seed. **Whose job is it to upload those?** SOS audit center must already have manifest, a big hole not to also have the redacted CVRs in terms of provenence and security.
7. Data Map: umm seems ok?
8. Seed: already done
9. Extracts: Enter 19 "county sample count" (from actual 2020 election). Choose "Build an Extract". **Error: "the prediction has no draws in Morgan"** Stuck on this.
===================================================
### 11/16/26

https://github.com/nealmcb/anonymize_cvr/blob/main/docs/QUICKSTART.md

Download anonymize_cvr.py from the release page:

https://github.com/nealmcb/anonymize_cvr/releases/latest

* goes to https://github.com/nealmcb/anonymize_cvr/releases/tag/v0.4.0
* Put "what changed" into Release note link for this version. This document just for downloading
* anonomize_cvr.py link points to https://github.com/nealmcb/anonymize_cvr/releases/download/v0.4.0/anonymize_cvr.py. 
* standard thing is to go to Download page, perhaps put version on that download name, since there may already be a file with that name.
* Checking the file you downloaded with sha: give instructions for Mac and Linux. Repeated here and in QUICKSTART
* "See docs/RELEASE.md for checking the signatures." consolidate in one place, probably here, so they dont have to be jumping all over.

sha256sum anonymize_cvr.py
0bfb5f5381c00223553299f51f0e4ad5eaa36bb03d8d09c882f5799715ea0971  anonymize_cvr.py

from SHA256SUMS
0bfb5f5381c00223553299f51f0e4ad5eaa36bb03d8d09c882f5799715ea0971  anonymize_cvr.py

what is SHA256SUMS.asc ? is that standard file extendion for PGP ?

3. Start it

linux: in Properties, choose "Executable as Program". 
Then Right-click "Run as Program".

Shell message:

"No command-line arguments were given, so the graphical interface was requested,
but tkinter is not available: No module named 'tkinter'.
Install tkinter (for example the python3-tk package), or run anonymize_cvr.py
from the command line; try --help for the options.
"

sudo apt update
sudo apt install python3-tk

Then Right-click "Run as Program".

Increate Tk window size, some of the text is obscured [here](screenshots/tk1.png)
check boxes too small [here](screenshots/tk2.png)
Consider leaving off the style column option.
In the report, put DONE or FINISHED at the end.

5. Redact

"Publish the copy you upload to the RLA tool, which leaves out the CountingGroup column. That column shows how each ballot was cast (by mail, in person), and can identify a voter."

to the RLA tool -> to the SOS ??
That column shows how each ballot was cast (by mail, in person), and can identify a voter. -> That column shows how each ballot was cast (by mail, in person), which can identify a voter.

Why not write the file anyway, and use that?

6. Excel

Don't open the redacted CVR in Excel and save it again: Excel can silently change ballot IDs such as 3-19-7 into dates (3/19/2007), damaging the file. ->

You can open in Excel to look at it, but be sure not to change it or save it. Public verifiers need the redacted file as it was written. Even if you dont change it, 
Excel can silently change ballot IDs such as 3-19-7 into dates (3/19/2007), damaging the file.


Add instructions to run verify

> verify_redaction.py /home/joncifer/rla/cases/corla/2026/cvrs/Morgan-unredact.csv /home/joncifer/rla/cases/corla/2026/cvrs/Morgan-unredact-redacted.csv

2 vote column(s) in 1 contest(s) say "Redacted" in the aggregation line; their totals are unknown and are not compared, and every ballot row must leave them empty:
'Buffalo School District RE-4J Referred Ballot Issue 5A (Vote For=1)'
Verification passed: 20,870 rows checked, all known vote totals match.

Note that we do have their vote totals from the reported totals.

=============================

CVR upload

on status of Upload Morgan-CVR_Export_20261113104631-redacted.csv:

Rows read  20871
Ballots grouped  20820    ->  Rows unredacted
Rows already redacted  50 ->  Rows redacted
Aggregate rows  1

Seed

Enter the seed again; A new entry replaces the seed in effect; a different value is flagged as a change.

seems kind of dangerous.










