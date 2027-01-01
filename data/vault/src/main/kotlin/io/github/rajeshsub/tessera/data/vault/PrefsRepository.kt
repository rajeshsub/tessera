package io.github.rajeshsub.tessera.data.vault

import kotlinx.coroutines.flow.Flow

interface PrefsRepository {
    val clipboardTimeoutSeconds: Flow<Int>
    val theme: Flow<String>
    val lastBackupTimestamp: Flow<Long>

    suspend fun setClipboardTimeout(seconds: Int)

    suspend fun setTheme(theme: String)

    suspend fun setLastBackupTimestamp(millis: Long)
}
