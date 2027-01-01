package io.github.rajeshsub.tessera.feature.vault.unlock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.data.vault.BiometricKeystore
import io.github.rajeshsub.tessera.data.vault.PassphraseDue
import io.github.rajeshsub.tessera.data.vault.UnlockResult
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.feature.vault.backup.Io
import io.github.rajeshsub.tessera.feature.vault.backup.RestoreResult
import io.github.rajeshsub.tessera.feature.vault.backup.restoreFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.InputStream
import javax.crypto.Cipher
import javax.inject.Inject

@HiltViewModel
class UnlockViewModel
    @Inject
    constructor(
        val vaultRepository: VaultRepository,
        val biometricKeystore: BiometricKeystore,
        private val passphraseDue: PassphraseDue,
        @Io private val io: CoroutineDispatcher,
    ) : ViewModel() {
        sealed interface State {
            data object Idle : State

            data object Busy : State

            data object Unlocked : State

            /** The passphrase isn't the problem. The file is. */
            data object Damaged : State

            data class Error(
                val message: String,
            ) : State
        }

        private val _state = MutableStateFlow<State>(State.Idle)
        val state: StateFlow<State> = _state

        private val _exists = MutableStateFlow(vaultRepository.exists)

        /** Whether there is a vault to unlock. If not, a passphrase has to be made first. */
        val exists: StateFlow<Boolean> = _exists

        enum class Way {
            FINGERPRINT,
            PASSPHRASE,

            /** The fingerprint is on, but the passphrase is asked for this time. */
            PASSPHRASE_IS_DUE,

            /** The fingerprint was on and can't open the vault any more. */
            FINGERPRINT_IS_LOST,
        }

        private val _way =
            MutableStateFlow(
                when {
                    !biometricKeystore.isEnrolled() -> Way.PASSPHRASE
                    passphraseDue.isDue -> Way.PASSPHRASE_IS_DUE
                    else -> Way.FINGERPRINT
                },
            )

        /** How the vault is to be opened. The passphrase always works. */
        val way: StateFlow<Way> = _way

        val awaitsBackupPassphrase: StateFlow<Boolean> get() = vaultRepository.awaitsBackupPassphrase

        // Set before the coroutine starts, so a second press finds it.
        private fun whenFree(work: suspend () -> Unit) {
            if (_state.value == State.Busy) return
            _state.value = State.Busy
            viewModelScope.launch { work() }
        }

        fun unlock(password: CharArray) {
            whenFree {
                val result = vaultRepository.unlock(password)
                if (result == UnlockResult.UNLOCKED) passphraseDue.typed()
                _state.value = stateAfter(result)
            }
        }

        fun createVault(password: CharArray) {
            whenFree {
                _state.value =
                    try {
                        vaultRepository.createVault(password)
                        passphraseDue.typed()
                        if (vaultRepository.isUnlocked.value) State.Unlocked else State.Idle
                    } catch (e: CancellationException) {
                        throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception,
                    ) {
                        State.Error("The vault couldn't be created. Is the phone full?")
                    }
            }
        }

        /** Null when the phone has thrown the key away, as it does when a fingerprint is added. */
        fun getBiometricDecryptCipher(): Cipher? =
            runCatching { biometricKeystore.getDecryptCipher() }.onFailure { loseFingerprint() }.getOrNull()

        private fun loseFingerprint() {
            biometricKeystore.deleteEnrollment()
            _way.value = Way.FINGERPRINT_IS_LOST
        }

        fun unlockWithBiometric(cipher: Cipher) {
            whenFree {
                try {
                    val password = biometricKeystore.decryptPassword(cipher)
                    val result = vaultRepository.unlock(password)
                    password.fill(' ')
                    // It is kept for another vault, and never will be right.
                    val isLost = result == UnlockResult.WRONG_PASSPHRASE
                    if (isLost) loseFingerprint()
                    _state.value = if (isLost) State.Idle else stateAfter(result)
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception,
                ) {
                    _state.value = State.Error("Your fingerprint didn't open it. Try again, or use your passphrase.")
                }
            }
        }

        private fun stateAfter(result: UnlockResult): State =
            when (result) {
                UnlockResult.UNLOCKED -> State.Unlocked
                UnlockResult.WRONG_PASSPHRASE ->
                    State.Error(
                        "That passphrase is not right. Your accounts are safe. " +
                            "Check for capital letters and try again.",
                    )
                UnlockResult.UNREADABLE -> State.Damaged
                UnlockResult.FAILED ->
                    State.Error("The phone couldn't open the vault just now. Close other apps and try again.")
                UnlockResult.LOCKED_MEANWHILE -> State.Idle
            }

        /** Puts a backup in the place of the vault, or where none is yet. */
        fun restore(openFile: () -> InputStream?) {
            whenFree {
                _state.value =
                    when (vaultRepository.restoreFrom(io, openFile)) {
                        RestoreResult.RESTORED -> State.Idle
                        RestoreResult.NOT_A_BACKUP -> State.Error("That file isn't a Tessera backup.")
                        RestoreResult.UNREADABLE -> State.Error("That file can't be read.")
                        RestoreResult.NOT_SAVED -> State.Error("The phone couldn't save the backup. Is it full?")
                    }
                _exists.value = vaultRepository.exists
            }
        }

        fun tryAgain() {
            _state.value = State.Idle
        }

        fun clearError() {
            if (_state.value is State.Error) _state.value = State.Idle
        }
    }
