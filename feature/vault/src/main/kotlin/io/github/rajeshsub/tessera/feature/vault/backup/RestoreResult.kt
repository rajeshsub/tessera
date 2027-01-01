package io.github.rajeshsub.tessera.feature.vault.backup

import io.github.rajeshsub.tessera.data.vault.VaultRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

enum class RestoreResult { RESTORED, NOT_A_BACKUP, UNREADABLE, NOT_SAVED }

/** Reads a chosen file and puts it in the place of the vault, or says why not, with nothing changed. */
internal suspend fun VaultRepository.restoreFrom(
    io: CoroutineDispatcher,
    openFile: () -> InputStream?,
): RestoreResult {
    val backup = withContext(io) { readBackup(openFile) } ?: return RestoreResult.UNREADABLE
    return try {
        if (replaceWithBackup(backup)) RestoreResult.RESTORED else RestoreResult.NOT_A_BACKUP
    } catch (
        @Suppress("SwallowedException") e: IOException,
    ) {
        RestoreResult.NOT_SAVED
    }
}

/** The bytes of a chosen file, or null when it can't be read or is too large to be a backup. */
internal fun readBackup(openFile: () -> InputStream?): ByteArray? =
    runCatching { openFile()?.use { it.readAtMost(MAX_BACKUP_BYTES) } }.getOrNull()

private fun InputStream.readAtMost(limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = read(chunk)
        if (read < 0) return out.toByteArray()
        out.write(chunk, 0, read)
        if (out.size() > limit) return null
    }
}

private const val MAX_BACKUP_BYTES = 16 * 1024 * 1024
