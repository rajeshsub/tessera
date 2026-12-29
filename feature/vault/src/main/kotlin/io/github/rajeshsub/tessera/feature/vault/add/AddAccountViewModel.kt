package io.github.rajeshsub.tessera.feature.vault.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.model.problem
import io.github.rajeshsub.tessera.core.otp.Base32
import io.github.rajeshsub.tessera.core.otp.OtpAuthUri
import io.github.rajeshsub.tessera.core.otp.OtpUriParams
import io.github.rajeshsub.tessera.core.otp.OtpUriResult
import io.github.rajeshsub.tessera.data.vault.MigrationBatch
import io.github.rajeshsub.tessera.data.vault.MigrationCollector
import io.github.rajeshsub.tessera.data.vault.MigrationRead
import io.github.rajeshsub.tessera.data.vault.OtpMigrationParser
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

/** Behind both the form and the scanner, which fills it. */
@HiltViewModel
class AddAccountViewModel
    @Inject
    constructor(
        private val vaultRepository: VaultRepository,
    ) : ViewModel() {
        sealed interface UiEffect {
            data object Saved : UiEffect

            data class Error(
                val message: String,
            ) : UiEffect
        }

        data class FormState(
            val label: String = "",
            val issuer: String = "",
            val secret: String = "",
            val type: OtpType = OtpType.TOTP,
            val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
            val digits: Int = 6,
            val period: Int = 30,
            val counter: Long = 0L,
        )

        sealed interface ScanState {
            /** Still looking. [message] says what was wrong with the last code, or which part comes next. */
            data class Looking(
                val message: String? = null,
            ) : ScanState

            /** The code is in the form, for the person to check and save. */
            data object FormFilled : ScanState

            data class Imported(
                val title: String,
                val details: String,
            ) : ScanState
        }

        private val _form = MutableStateFlow(FormState())
        val form: StateFlow<FormState> = _form

        private val _scan = MutableStateFlow<ScanState>(ScanState.Looking())
        val scan: StateFlow<ScanState> = _scan

        private val _effects = Channel<UiEffect>(capacity = Channel.BUFFERED)
        val effects = _effects.receiveAsFlow()

        private val exportParts = MigrationCollector()
        private var isSaving = false

        /** The form stays on screen for a moment after it is saved, and must not save again. */
        private var isSaved = false

        fun updateLabel(v: String) {
            _form.value = _form.value.copy(label = v)
        }

        fun updateIssuer(v: String) {
            _form.value = _form.value.copy(issuer = v)
        }

        fun updateSecret(v: String) {
            _form.value = _form.value.copy(secret = v.uppercase().trim())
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

        /** Called with the text of every new QR code the camera sees, until one is used. */
        fun onScanned(text: String) {
            if (_scan.value !is ScanState.Looking || isSaving) return
            when (val export = OtpMigrationParser.read(text)) {
                is MigrationRead.Batch -> onExportPart(export.batch)
                MigrationRead.Unreadable -> keepLooking("This export can't be read. Make a new one and scan it again.")
                MigrationRead.NotAnExport ->
                    when (val account = OtpAuthUri.read(text)) {
                        is OtpUriResult.Read -> fillForm(account.params)
                        is OtpUriResult.Refused -> keepLooking(messageFor(account.reason))
                    }
            }
        }

        /** The scanner has acted on its result, or was closed. */
        fun scanHandled() {
            _scan.value = ScanState.Looking()
        }

        private fun keepLooking(message: String) {
            _scan.value = ScanState.Looking(message)
        }

        private fun fillForm(params: OtpUriParams) {
            _form.value =
                FormState(
                    label = params.label,
                    issuer = params.issuer ?: "",
                    secret = Base32.encode(params.secret).trimEnd('='),
                    type = params.type,
                    algorithm = params.algorithm,
                    digits = params.digits,
                    period = params.period,
                    counter = params.counter,
                )
            _scan.value = ScanState.FormFilled
        }

        private fun onExportPart(batch: MigrationBatch) {
            when (val progress = exportParts.add(batch)) {
                is MigrationCollector.Progress.Waiting -> keepLooking(messageFor(progress))
                is MigrationCollector.Progress.Complete -> import(progress)
            }
        }

        private fun import(export: MigrationCollector.Progress.Complete) {
            isSaving = true
            viewModelScope.launch {
                try {
                    val count = vaultRepository.addAccounts(export.accounts)
                    _scan.value = importedState(count, export.refused)
                } catch (
                    @Suppress("SwallowedException") e: VaultLockedException,
                ) {
                    keepLooking("Tessera locked first, so nothing was added. Scan the export again.")
                } catch (
                    @Suppress("SwallowedException") e: IOException,
                ) {
                    keepLooking("The phone couldn't save, so nothing was added. Is it full?")
                } finally {
                    isSaving = false
                }
            }
        }

        fun save() {
            if (isSaving || isSaved) return
            isSaving = true
            viewModelScope.launch {
                try {
                    val effect = saveForm(_form.value)
                    isSaved = effect == UiEffect.Saved
                    _effects.send(effect)
                } finally {
                    isSaving = false
                }
            }
        }

        @Suppress("ReturnCount")
        private suspend fun saveForm(form: FormState): UiEffect {
            if (form.label.isBlank()) return UiEffect.Error("Label is required")
            val secret =
                runCatching { Base32.decode(form.secret) }.getOrElse { return UiEffect.Error("Invalid Base32 secret") }
            val account =
                Account(
                    id = UUID.randomUUID().toString(),
                    type = form.type,
                    label = form.label.trim(),
                    issuer = form.issuer.trim().takeIf { it.isNotEmpty() },
                    secret = secret,
                    algorithm = form.algorithm,
                    digits = form.digits,
                    period = form.period,
                    counter = form.counter,
                )
            account.problem()?.let { return UiEffect.Error(messageFor(it)) }
            return try {
                vaultRepository.addAccount(account)
                UiEffect.Saved
            } catch (
                @Suppress("SwallowedException") e: VaultLockedException,
            ) {
                UiEffect.Error("Tessera locked first. Press Save again.")
            } catch (
                @Suppress("SwallowedException") e: IOException,
            ) {
                UiEffect.Error("The phone couldn't save the account. Is it full?")
            }
        }
    }
