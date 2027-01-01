package io.github.rajeshsub.tessera.feature.vault.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.data.vault.OtpAuthUriExporter
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.feature.vault.backup.Io
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import javax.inject.Inject

@HiltViewModel
class ExportViewModel
    @Inject
    constructor(
        private val vaultRepository: VaultRepository,
        @Io private val io: CoroutineDispatcher,
    ) : ViewModel() {
        sealed interface UiEffect {
            data object ExportDone : UiEffect

            data class Error(
                val message: String,
            ) : UiEffect
        }

        private val _effects = Channel<UiEffect>(capacity = Channel.BUFFERED)
        val effects = _effects.receiveAsFlow()

        private val chosenFile = MutableStateFlow<(() -> OutputStream?)?>(null)

        /** True once the vault is open again and the chosen file waits for the person's yes. */
        val asksToExport: Flow<Boolean> =
            combine(chosenFile, vaultRepository.isUnlocked) { file, isOpen -> file != null && isOpen }

        /**
         * Choosing a file leaves the app, which locks the vault. So this asks first, once it is open
         * again: the one who unlocks it may not be the one who chose the file.
         */
        fun chooseFile(openFile: () -> OutputStream?) {
            chosenFile.value = openFile
        }

        fun cancelExport() {
            chosenFile.value = null
        }

        fun confirmExport() {
            val openFile = chosenFile.value ?: return
            chosenFile.value = null
            val accounts = vaultRepository.accounts.value
            viewModelScope.launch {
                runCatching {
                    val lines = accounts.joinToString("\n") { OtpAuthUriExporter.build(it) }
                    withContext(io) {
                        val file = checkNotNull(openFile()) { "The file can't be opened" }
                        file.use { it.write(lines.toByteArray(Charsets.UTF_8)) }
                    }
                }.onSuccess { _effects.send(UiEffect.ExportDone) }
                    .onFailure { _effects.send(UiEffect.Error("Nothing was exported. The file can't be written.")) }
            }
        }
    }
