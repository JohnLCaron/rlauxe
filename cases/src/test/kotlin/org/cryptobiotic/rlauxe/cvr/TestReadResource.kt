package org.cryptobiotic.rlauxe.cvr

import org.cryptobiotic.rlauxe.co.cvr.readCountyCvrs
import java.io.IOException
import kotlin.test.Test


class TestReadResource {

    @Test
    fun testReadResource() {
        println("Receiver class: ${this::class.java.name}")
        Thread.currentThread().contextClassLoader.getResources("").toList().forEach { url ->
            println("  $url")
        }

        val resourcePath =                    "data/cases/boulder2023/Redacted-2023Coordinated-CVR.csv"
        val cvrsSource =  "/resources/data/cases/boulder2023/Redacted-2023Coordinated-CVR.csv"

        // dont use the classLoader()
        val stream =
            object {}.javaClass.getResourceAsStream("/resources/data/cases/boulder2023/Redacted-2023Coordinated-CVR.csv") ?: throw IOException("$resourcePath does not exist")


        val cvrs =  readCountyCvrs(cvrsSource)
    }
}

// file:/home/stormy/dev/github/rla/rlauxe/cases/build/resources/main/
//     /home/stormy/dev/github/rla/rlauxe/cases/build/resources/main/resources/data/cases/boulder2023/Redacted-2023Coordinated-CVR.csv
//

/*
// 1. Check what class receiver is actually being used
println("Receiver class: ${this::class.java.name}")

// 2. Print all root directories/JARs visible to the ClassLoader
Thread.currentThread().contextClassLoader.getResources("").toList().forEach { url ->
    println("Classpath root: $url")
}

 */