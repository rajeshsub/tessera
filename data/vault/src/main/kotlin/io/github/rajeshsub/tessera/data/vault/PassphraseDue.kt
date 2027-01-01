package io.github.rajeshsub.tessera.data.vault

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Whether the fingerprint isn't enough this time. The passphrase is asked for after the phone has
 * restarted and every two weeks, so that it isn't forgotten: nothing else opens a backup.
 */
class PassphraseDue(
    private val file: File,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val bootCount: () -> Int,
) {
    /** True as well when it isn't known when it was typed, or when that lies ahead of the clock. */
    val isDue: Boolean
        get() {
            val (boot, typedAt) = runCatching { file.readText().split(' ').map(String::toLong) }.getOrNull().orPair()
            val since = currentTimeMillis() - typedAt
            return boot != bootCount().toLong() || since !in 0..TWO_WEEKS_MS
        }

    /** Called each time the passphrase has opened the vault. */
    fun typed() {
        // If this fails, it is asked for once more.
        runCatching { file.writeText("${bootCount()} ${currentTimeMillis()}") }
    }

    private fun List<Long>?.orPair(): List<Long> = this?.takeIf { it.size == 2 } ?: listOf(-1, 0)

    private companion object {
        val TWO_WEEKS_MS = TimeUnit.DAYS.toMillis(14)
    }
}
