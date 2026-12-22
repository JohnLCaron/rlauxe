package org.cryptobiotic.rlauxe.verify

import org.cryptobiotic.rlauxe.util.Stopwatch

fun verifyAll(topdir: String) {
    val stopwatchAll = Stopwatch()
    val stopwatch = Stopwatch()
    println("VerifyElectionCommitment on $topdir")
    val verifyECResults = VerifyElectionCommitment(topdir).verify()
    println( "VerifyAuditCommitment failed = ${verifyECResults.hasErrors}\n ${verifyECResults}" )
    println("VerifyElectionCommitment took $stopwatch")

    stopwatch.start()
    println("VerifyAuditCommitment")
    val verifyACResults = VerifyAuditCommitment(topdir).verify()
    println( "VerifyAuditCommitment failed = ${verifyACResults.hasErrors}\n ${verifyACResults}" )
    println("VerifyAuditCommitment took $stopwatch")

    stopwatch.start()
    println("VerifyAuditRecord")
    val verifyAR = VerifyAuditRecord(topdir).verify()
    println( "VerifyAuditRecord VerifyAuditRecord failed = ${verifyAR.hasErrors}\n ${verifyAR}" )
    println("took $stopwatch")

    stopwatch.start()
    println("VerifyAuditRoundCommitment")
    val verifyARC = VerifyAuditRoundCommitment(topdir).verify()
    println( "VerifyAuditRoundCommitment failed = ${verifyARC.hasErrors}\n ${verifyARC}" )
    println("VerifyAuditRoundCommitment took $stopwatch")

    println("\nverifyAll all took $stopwatchAll")
}
