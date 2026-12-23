package org.cryptobiotic.create

import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.verify.verifyAll
import kotlin.test.Test

class TestVerifyAll {

    @Test
    fun testVerifyCorla2020() {
        verifyAll("$cases/corla/2020")
    }
    // contest 155 Npop 286160 disagree with cards = 286159
    //contest 175 Npop 286160 disagree with cards = 286159
    //contest 176 Npop 286161 disagree with cards = 286159
    //contest 177 Npop 286161 disagree with cards = 286159
    //contest 178 Npop 286161 disagree with cards = 286159
    //contest 179 Npop 286161 disagree with cards = 286159
    //contest 180 Npop 286161 disagree with cards = 286159
    //contest 181 Npop 286161 disagree with cards = 286159
    //contest 539 Npop 38500 disagree with cards = 38499
    //contest 223 Npop 227569 disagree with cards = 227567
    //contest 224 Npop 227569 disagree with cards = 227567
    //contest 226 Npop 227570 disagree with cards = 227567
    //contest 151 Npop 40382 disagree with cards = 40381
    //contest 599 votes disagree with sumWithPool = ContestTabulation(id=599 isIrv=false, voteForN=3, votes=[0=535, 1=496, 2=636, 3=369, 4=529], nvotes=2565 ncards=1176, undervotes=963
    //    contestVotes = {0=535, 1=0, 2=636, 3=369, 4=529}
    //    sumWithPools = {0=535, 1=496, 2=636, 3=369, 4=529}
    //    allVotes = {0=535, 1=496, 2=636, 3=369, 4=529}
    //    cvrVotes = {0=535, 1=496, 2=636, 3=369, 4=529}
    //    poolVotes = null
    //  verifyOApools margin does not agree for contest 599 cassorter 'OneAuditClcaAssorter for contest Town of Granby Board of Trustees (599) assorterMargin=0.5408163265306123 noerror=0.68531469
    //  assorter= Plurality winner=2 loser=1 reportedMargin=54.0816% dilutedMargin=54.0816%
    //     margin= 54.0816% cardPools assortMargin= 11.9048% ncards=1176 Npop=1176
    //  verifyOApools margin does not agree for contest 599 cassorter 'OneAuditClcaAssorter for contest Town of Granby Board of Trustees (599) assorterMargin=0.4549319727891156 noerror=0.64722069
    //  assorter= Plurality winner=0 loser=1 reportedMargin=45.4932% dilutedMargin=45.4932%
    //     margin= 45.4932% cardPools assortMargin= 3.3163% ncards=1176 Npop=1176
    //  verifyOApools margin does not agree for contest 599 cassorter 'OneAuditClcaAssorter for contest Town of Granby Board of Trustees (599) assorterMargin=0.44982993197278914 noerror=0.64509051
    //  assorter= Plurality winner=4 loser=1 reportedMargin=44.9830% dilutedMargin=44.9830%
    //     margin= 44.9830% cardPools assortMargin= 2.8061% ncards=1176 Npop=1176
    //  verifyOApools margin does not agree for contest 226 cassorter 'OneAuditClcaAssorter for contest District Court Judge - 8th Judicial District - Villasenor (226) assorterMargin=0.13000834907940415 noerror=0.53476175
    //  assorter= Plurality winner=0 loser=1 reportedMargin=13.0008% dilutedMargin=13.0008%
    //     margin= 13.0008% cardPools assortMargin= 13.0010% ncards=227567 Npop=227570
    //  verifyOAassortAvg margin does not agree for contest 599 assorter ' Plurality winner=2 loser=1 reportedMargin=54.0816% dilutedMargin=54.0816%'
    //     margin= 54.0816% cvrs.assortMargin= 11.9048% ncards=1176 Npop=1176
    //  verifyOAassortAvg margin does not agree for contest 599 assorter ' Plurality winner=0 loser=1 reportedMargin=45.4932% dilutedMargin=45.4932%'
    //     margin= 45.4932% cvrs.assortMargin= 3.3163% ncards=1176 Npop=1176
    //  verifyOAassortAvg margin does not agree for contest 599 assorter ' Plurality winner=4 loser=1 reportedMargin=44.9830% dilutedMargin=44.9830%'
    //     margin= 44.9830% cvrs.assortMargin= 2.8061% ncards=1176 Npop=1176
    //  verifyOAassortAvg margin does not agree for contest 226 assorter ' Plurality winner=0 loser=1 reportedMargin=13.0008% dilutedMargin=13.0008%'
    //     margin= 13.0008% cvrs.assortMargin= 13.0010% ncards=227567 Npop=227570
}