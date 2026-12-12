package org.cryptobiotic.rlauxe.co.input

import org.cryptobiotic.rlauxe.corlaInput.County2020InputNoCvrs
import org.cryptobiotic.rlauxe.corlaInput.CountyInput
import org.cryptobiotic.rlauxe.util.Locations.auditcenter

open class Co2020Gsim(ac:String?=auditcenter): Co2020G(ac) {

    override fun corlaCountyInput(countyName: String): CountyInput? {
        return if (counties().contains(countyName)) {
            County2020InputNoCvrs(countyName)
        } else null
    }

}