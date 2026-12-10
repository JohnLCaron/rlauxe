package org.cryptobiotic.rlauxe.util

object Locations {
    val home: String = System.getProperty("user.home")
    val user: String = System.getProperty("user.name")
    val startingDir: String = System.getProperty("user.dir")

    // /home/stormy/dev/github/rla/rlauxe/cases/src/test/data/Boulder2024

    // TODO allow setting an environment variable for external developers
    val library = if (user == "joncifer") "$home/IdeaProjects/rlauxe/cases/build/libs" else "$home/dev/github/rla/rlauxe/cases/build/libs"
    val auditcenter = if (user == "joncifer") "$home/IdeaProjects/nealmcb/auditcenter" else "$home/datadrive/github/nealmcb/auditcenter"
    val testdataDir = "$home/rla/test"
    val plotsDir = "$home/rla/plots"
    val cases       = if (user == "joncifer") "$home/rla/cases" else "$home/datadrive/rla/cases"
    val redacted2020 = if (user == "joncifer") "$home/rla/cases/corla/2020r/cvrs" else "/home/stormy/rla/temp/Anonomice/2020/"

    fun votedatabase(county: String): String {
        return if (user == "joncifer") "$home/rla/cases/corla/2020/cvrs/${county}.csv" else
            "$home/datadrive/votedatabase/$county/cvr.csv"
    }

}

