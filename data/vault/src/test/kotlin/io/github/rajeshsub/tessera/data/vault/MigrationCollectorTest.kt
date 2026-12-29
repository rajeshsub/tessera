package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.data.vault.MigrationCollector.Progress
import org.junit.Assert.assertEquals
import org.junit.Test

class MigrationCollectorTest {
    private val collector = MigrationCollector()

    private fun part(
        index: Int,
        size: Int = 3,
        id: Int = 1,
    ): MigrationBatch {
        val link =
            exportLink(
                exportEntry(name = "$id-$index"),
                exportEntry(key = ByteArray(0)),
                size = size,
                index = index,
                id = id,
            )
        return (OtpMigrationParser.read(link) as MigrationRead.Batch).batch
    }

    @Test fun singlePartIsCompleteAtOnce() {
        val done = collector.add(part(0, size = 1)) as Progress.Complete
        assertEquals(listOf("1-0"), done.accounts.map { it.label })
        assertEquals(1, done.refused.size)
    }

    @Test fun partsInAnyOrderComeOutInTheRightOrderOnceAllAreIn() {
        assertEquals(Progress.Waiting(listOf(3), 3, startedOver = false), collector.add(part(2)))
        assertEquals(Progress.Waiting(listOf(1, 3), 3, startedOver = false), collector.add(part(0)))
        val done = collector.add(part(1)) as Progress.Complete
        assertEquals(listOf("1-0", "1-1", "1-2"), done.accounts.map { it.label })
        assertEquals(3, done.refused.size)
    }

    @Test fun repeatedPartCountsOnce() {
        collector.add(part(0))
        assertEquals(Progress.Waiting(listOf(1), 3, startedOver = false), collector.add(part(0)))
    }

    @Test fun partOfAnotherExportStartsOverAndMixesNothing() {
        collector.add(part(0))
        collector.add(part(1))
        assertEquals(Progress.Waiting(listOf(3), 3, startedOver = true), collector.add(part(2, id = 2)))
    }

    @Test fun nextExportStartsClean() {
        collector.add(part(0, size = 1))
        assertEquals(Progress.Waiting(listOf(1), 3, startedOver = false), collector.add(part(0, id = 9)))
    }
}
