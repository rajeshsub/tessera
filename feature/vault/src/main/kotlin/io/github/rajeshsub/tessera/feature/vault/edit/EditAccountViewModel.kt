package io.github.rajeshsub.tessera.feature.vault.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.model.problem
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.feature.vault.add.messageFor
import io.github.rajeshsub.tessera.feature.vault.navigation.EditAccount
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class EditAccountViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val vaultRepository: VaultRepository,
    ) : ViewModel() {
        sealed interface UiEffect {
            data object Saved : UiEffect

            data object Deleted : UiEffect

            data class Error(
                val message: String,
            ) : UiEffect
        }

        data class FormState(
            val label: String = "",
            val issuer: String = "",
            val type: OtpType = OtpType.TOTP,
            val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
            val digits: Int = 6,
            val period: Int = 30,
            val counter: Long = 0L,
        )

        private val accountId: String = checkNotNull(savedStateHandle[EditAccount::accountId.name])

        private val _form = MutableStateFlow(FormState())
        val form: StateFlow<FormState> = _form

        private val _effects = Channel<UiEffect>(capacity = Channel.BUFFERED)
        val effects = _effects.receiveAsFlow()

        init {
            viewModelScope.launch {
                // The list is empty while the vault is locked, so wait until the account is there.
                val account = vaultRepository.accounts.mapNotNull { it.find { a -> a.id == accountId } }.first()
                _form.value =
                    FormState(
                        label = account.label,
                        issuer = account.issuer ?: "",
                        type = account.type,
                        algorithm = account.algorithm,
                        digits = account.digits,
                        period = account.period,
                        counter = account.counter,
                    )
            }
        }

        fun updateLabel(v: String) {
            _form.value = _form.value.copy(label = v)
        }

        fun updateIssuer(v: String) {
            _form.value = _form.value.copy(issuer = v)
        }

        fun updateType(v: OtpType) {
            _form.value = _form.value.copy(type = v)
        }

        fun updateAlgorithm(v: OtpAlgorithm) {
            _form.value = _form.value.copy(algorithm = v)
        }

        fun updateDigits(v: Int) {
            _form.value = _form.value.copy(digits = v)
        }

        fun updatePeriod(v: Int) {
            _form.value = _form.value.copy(period = v)
        }

        fun updateCounter(v: Long) {
            _form.value = _form.value.copy(counter = v)
        }

        fun save() {
            once { saveForm(_form.value) }
        }

        private var isBusy = false

        /** The screen stays for a moment after it is done, and must not save or delete again. */
        private var isDone = false

        private fun once(change: suspend () -> UiEffect) {
            if (isBusy || isDone) return
            isBusy = true
            viewModelScope.launch {
                val effect = change()
                isDone = effect !is UiEffect.Error
                isBusy = false
                _effects.send(effect)
            }
        }

        @Suppress("ReturnCount")
        private suspend fun saveForm(form: FormState): UiEffect {
            if (form.label.isBlank()) return UiEffect.Error("Label is required")
            val existing =
                vaultRepository.accounts.value.find { it.id == accountId }
                    ?: return UiEffect.Error("Account not found")
            val changed =
                existing.copy(
                    label = form.label.trim(),
                    issuer = form.issuer.trim().takeIf { it.isNotEmpty() },
                    type = form.type,
                    algorithm = form.algorithm,
                    digits = form.digits,
                    period = form.period,
                    counter = form.counter,
                )
            changed.problem()?.let { return UiEffect.Error(messageFor(it)) }
            return whileUnlocked {
                vaultRepository.updateAccount(changed)
                UiEffect.Saved
            }
        }

        fun delete() {
            once {
                whileUnlocked {
                    vaultRepository.deleteAccount(accountId)
                    UiEffect.Deleted
                }
            }
        }

        private suspend fun whileUnlocked(change: suspend () -> UiEffect): UiEffect =
            try {
                change()
            } catch (
                @Suppress("SwallowedException") e: VaultLockedException,
            ) {
                UiEffect.Error("Tessera locked first. Nothing was changed.")
            } catch (
                @Suppress("SwallowedException") e: IOException,
            ) {
                UiEffect.Error("The phone couldn't save the change. Is it full?")
            }
    }
