package io.github.rajeshsub.tessera.feature.vault.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.data.vault.OtpAuthUriExporter
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.data.vault.awaitUnlocked
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.OutputStream
import javax.inject.Inject

@HiltViewModel
class ExportViewModel
    @Inject
    constructor(
        private val vaultRepository: VaultRepository,
    ) : ViewModel() {
        sealed interface UiEffect {
            data object ExportDone : UiEffect

            data class Error(
                val message: String,
            ) : UiEffect
        }

        private val _effects = Channel<UiEffect>(capacity = Channel.BUFFERED)
        val effects = _effects.receiveAsFlow()

        /**
         * Choosing a file leaves the app, which locks the vault. So this waits until it is open
         * again: written before that, the file would be empty.
         */
        fun exportPlaintext(openFile: () -> OutputStream?) {
            viewModelScope.launch {
                // Not for ever: a file of plain keys must not appear at an unlock hours later.
                if (withTimeoutOrNull(MAX_WAIT_MS) { vaultRepository.awaitUnlocked() } == null) {
                    _effects.send(UiEffect.Error("Nothing was exported, because Tessera stayed locked"))
                    return@launch
                }
                runCatching {
                    val outputStream = checkNotNull(openFile()) { "The file can't be opened" }
                    val uris =
                        vaultRepository.accounts.value
                            .joinToString("\n") { OtpAuthUriExporter.build(it) }
                    outputStream.use { it.write(uris.toByteArray(Charsets.UTF_8)) }
                    _effects.send(UiEffect.ExportDone)
                }.onFailure {
                    _effects.send(UiEffect.Error("Export failed"))
                }
            }
        }

        private companion object {
            const val MAX_WAIT_MS = 120_000L
        }
    }
