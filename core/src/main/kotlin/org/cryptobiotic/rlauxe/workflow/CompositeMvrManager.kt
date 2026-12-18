package org.cryptobiotic.rlauxe.workflow

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.*
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.audit.CvrIF
import org.cryptobiotic.rlauxe.audit.CardPool
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.persist.CompositeRecordIF
import org.cryptobiotic.rlauxe.persist.Publisher
import org.cryptobiotic.rlauxe.persist.csv.readCardPoolCsvFile
import org.cryptobiotic.rlauxe.persist.json.readCardStylesJsonFileUnwrapped
import java.nio.file.Files
import kotlin.io.path.Path

// TODO generalize using more than just first component
open class CompositeMvrManager(
    val auditRecord: CompositeRecordIF,
    val config: Config,
    val contestsUA: List<ContestWithAssertions>,
    val mvrWrite: Boolean = true
): MvrManager {

    val publisher = Publisher(auditRecord.componentRecords.first().topdir)

    override fun styles(): List<StyleIF> {
        return readBatchesComposite(publisher)
    }

    override fun makeMvrCardPairsForRound(round: Int): List<Pair<CvrIF, AuditableCard>> {
        TODO("Not yet implemented")
    }

    override fun writeMvrsForRound(round: Int): Int {
        TODO("Not yet implemented")
    }

    override fun sortedManifest(): SortedManifest {
        return auditRecord.readSortedManifest(styles())
    }

    override fun pools(): List<CardPool>? {
        return readPoolsComposite(publisher)
    }

    private fun readBatchesComposite(publisher: Publisher): List<StyleIF> {
        return if (Files.exists(Path(publisher.cardStylesFile())))
            readCardStylesJsonFileUnwrapped(publisher.cardStylesFile())
        else throw RuntimeException("${publisher.cardStylesFile()} does not exist")
    }

    private fun readPoolsComposite(publisher: Publisher): List<CardPool>? {
        return if (!Files.exists(Path(publisher.cardPoolsFile()))) null else {
            val infos = contestsUA.associate { it.id to it.contest.info() }
            readCardPoolCsvFile(publisher.cardPoolsFile(), infos)
        }
    }

    companion object {
        private val logger = KotlinLogging.logger("CompositeMvrManager")
        private val checkValidity = true
    }
}