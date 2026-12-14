package org.cryptobiotic.rlauxe.co.corla

import java.util.*
import java.util.function.Consumer
import kotlin.test.Test

enum class CM {population, nmvrs, nc, auditReason,  marginInVotes, counties, cvrCounties, estMvrs}

// val CorlaMetadata = EnumMap<Corla, String>(Corla::class.java)


class CorlaMeta() : EnumMap<CM, String>(CM::class.java) {
    fun load(from: MutableMap<String, String>) {

    }
    fun offload(to: MutableMap<String, String>) {
        entries.forEach {
            to["Corla.${it.key.name}"] = it.value
        }
    }
}

class Testit {

    @Test
    fun testit() {
        val test = CorlaMeta()
        test[CM.population] = "hhhe"
        test[CM.nmvrs] = "zap"
        test.forEach{ println(it)}

        val info = mutableMapOf<String, String>()
        test.offload(info)
        info.forEach{ println(it)}


    }
}