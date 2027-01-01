package io.github.rajeshsub.tessera.data.vault

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class PassphraseDueTest {
    @get:Rule val folder = TemporaryFolder()

    private var now = 1_800_000_000_000
    private var boots = 4
    private val file by lazy { File(folder.root, "typed") }
    private val due by lazy { PassphraseDue(file, { now }) { boots } }

    @Test fun dueUntilItWasTypedOnce() {
        assertTrue(due.isDue)
        due.typed()
        assertFalse(due.isDue)
    }

    @Test fun dueAfterTwoWeeks() {
        due.typed()
        now += TimeUnit.DAYS.toMillis(14)
        assertFalse(due.isDue)
        now += 1
        assertTrue(due.isDue)
    }

    @Test fun dueAfterARestart() {
        due.typed()
        boots++
        assertTrue(due.isDue)
    }

    @Test fun dueWhenTheClockWasSetBackOrTheFileIsDamaged() {
        due.typed()
        now -= 1
        assertTrue(due.isDue)
        file.writeText("4")
        assertTrue(due.isDue)
        file.writeText("x y")
        assertTrue(due.isDue)
    }
}
