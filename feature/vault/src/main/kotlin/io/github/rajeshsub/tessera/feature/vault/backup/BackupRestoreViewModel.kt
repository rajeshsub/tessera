package io.github.rajeshsub.tessera.feature.vault.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.data.vault.PrefsRepository
import io.github.rajeshsub.tessera.data.vault.SafBackupManager
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.data.vault.awaitUnlocked
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

@HiltViewModel
class BackupRestoreViewModel
    @Inject
    constructor(
        private val safBackupManager: SafBackupManager,
        private val vaultRepository: VaultRepository,
        private val prefsRepository: PrefsRepository,
    ) : ViewModel() {
        sealed interface UiEffect {
            data object BackupDone : UiEffect

            data class Error(
                val message: String,
            ) : UiEffect
        }

        private val _effects = Channel<UiEffect>(capacity = Channel.BUFFERED)
        val effects = _effects.receiveAsFlow()

        // Choosing a file leaves the app, which locks the vault. The backup is a copy of the locked
        // file, so it's written at once. What it came to is told after unlocking.
        fun backup(outputStream: OutputStream) {
            viewModelScope.launch {
                runCatching {
                    outputStream.use(safBackupManager::backup)
                    prefsRepository.setLastBackupTimestamp(System.currentTimeMillis())
                    vaultRepository.awaitUnlocked()
                    _effects.send(UiEffect.BackupDone)
                }.onFailure {
                    _effects.send(UiEffect.Error("Backup failed: ${it.message}"))
                }
            }
        }

        private val chosenBackup = MutableStateFlow<ByteArray?>(null)

        /** True while a chosen backup waits for the person's yes. */
        val asksToRestore: Flow<Boolean> = chosenBackup.map { it != null }

        /** Reads the chosen file. Nothing is replaced before [confirmRestore]. */
        fun chooseBackup(openFile: () -> InputStream?) {
            viewModelScope.launch {
                vaultRepository.awaitUnlocked()
                runCatching { checkNotNull(openFile()).use { it.readAtMost(MAX_BACKUP_BYTES) } }
                    .onSuccess { chosenBackup.value = it }
                    .onFailure { _effects.send(UiEffect.Error("That file can't be read")) }
            }
        }

        fun cancelRestore() {
            chosenBackup.value = null
        }

        /** Afterwards the vault is locked, and the unlock screen says which passphrase it needs. */
        fun confirmRestore() {
            val backup = chosenBackup.value ?: return
            chosenBackup.value = null
            viewModelScope.launch {
                try {
                    if (!vaultRepository.replaceWithBackup(backup)) {
                        _effects.send(UiEffect.Error("That file isn't a Tessera backup. Nothing was changed."))
                    }
                } catch (
                    @Suppress("SwallowedException") e: IOException,
                ) {
                    _effects.send(
                        UiEffect.Error("The phone couldn't save the backup. Nothing was changed. Is it full?"),
                    )
                }
            }
        }

        private fun InputStream.readAtMost(limit: Int): ByteArray {
            val bytes = readUpTo(limit + 1)
            require(bytes.size <= limit) { "Too large for a backup" }
            return bytes
        }

        private fun InputStream.readUpTo(count: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
            while (out.size() < count) {
                val read = read(chunk, 0, minOf(chunk.size, count - out.size()))
                if (read < 0) break
                out.write(chunk, 0, read)
            }
            return out.toByteArray()
        }

        private companion object {
            const val MAX_BACKUP_BYTES = 16 * 1024 * 1024
        }
    }
