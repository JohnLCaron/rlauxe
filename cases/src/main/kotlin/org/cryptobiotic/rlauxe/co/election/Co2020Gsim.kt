package org.cryptobiotic.rlauxe.co.election

import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.county.CountyInputNoCvrs
import org.cryptobiotic.rlauxe.util.Locations.auditcenter

open class Co2020Gsim(ac:String?=auditcenter): Co2020G(ac) {

    override fun corlaCountyInput(countyName: String): CountyInput? {
        return if (counties().contains(countyName)) {
            CountyInputNoCvrs(countyName, manifestFile(countyName), year)
        } else null
    }

}