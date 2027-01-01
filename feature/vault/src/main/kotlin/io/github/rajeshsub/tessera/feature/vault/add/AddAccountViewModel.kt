package io.github.rajeshsub.tessera.feature.vault.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.OtpProblem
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
import io.github.rajeshsub.tessera.data.vault.awaitUnlocked
import io.github.rajeshsub.tessera.feature.vault.icons.OwnPicture
import io.github.rajeshsub.tessera.feature.vault.list.CodeClipboard
import io.github.rajeshsub.tessera.feature.vault.ui.CodeSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

/** What is known of the new account so far. The scanner and the person both fill it. */
data class AddForm(
    val service: String = "",
    val account: String = "",
    val key: String = "",
    val settings: CodeSettings = CodeSettings(),
    val icon: AccountIcon = AccountIcon.Automatic,
    val group: String? = null,
)

/** What is wrong with the form, under the field that it is about. Gone as soon as that field is changed. */
data class AddErrors(
    val service: String? = null,
    val key: String? = null,
    val settings: String? = null,
    /** Not about one field. */
    val save: String? = null,
)

sealed interface ScanState {
    data class Looking(
        val title: String = "Point the camera at the QR code",
        val details: String = "It reads by itself. There is nothing to press.",
        val isProblem: Boolean = false,
        /** The parts of an export that are in, and how many there are. */
        val partsIn: List<Int> = emptyList(),
        val parts: Int = 0,
    ) : ScanState

    /** The code is in the form, for the person to check and save. */
    data object FormFilled : ScanState

    data class Imported(
        val report: ImportReport,
    ) : ScanState
}

/** One view model for the scanner, the forms, the icons and the report, so they all show the same account. */
@HiltViewModel
class AddAccountViewModel
    @Inject
    constructor(
        private val vaultRepository: VaultRepository,
        private val clipboard: CodeClipboard,
    ) : ViewModel() {
        private val _form = MutableStateFlow(AddForm())
        val form: StateFlow<AddForm> = _form

        private val _errors = MutableStateFlow(AddErrors())
        val errors: StateFlow<AddErrors> = _errors

        private val _scan = MutableStateFlow<ScanState>(ScanState.Looking())
        val scan: StateFlow<ScanState> = _scan

        private val _isSaved = MutableStateFlow(false)
        val isSaved: StateFlow<Boolean> = _isSaved

        val accounts: StateFlow<List<Account>> =
            vaultRepository.accounts.stateIn(viewModelScope, SharingStarted.Eagerly, vaultRepository.accounts.value)

        val ownPicture = OwnPicture(viewModelScope, ::changeIcon)

        private val exportParts = MigrationCollector()
        private var isSaving = false
        private var isFromScan = false
        private var pastedKey: String? = null

        fun changeService(text: String) {
            _form.value = _form.value.copy(service = text)
            _errors.value = _errors.value.copy(service = null, save = null)
        }

        fun changeAccount(text: String) {
            _form.value = _form.value.copy(account = text)
            _errors.value = _errors.value.copy(save = null)
        }

        fun changeKey(text: String) {
            _form.value = _form.value.copy(key = text)
            _errors.value = _errors.value.copy(key = null, save = null)
        }

        /** The clipboard is cleared once the account is saved, because any app in front can read it. */
        fun pasteKey(text: String) {
            pastedKey = text
            changeKey(text.trim())
        }

        fun changeSettings(settings: CodeSettings) {
            _form.value = _form.value.copy(settings = settings)
            _errors.value = _errors.value.copy(settings = null, save = null)
        }

        fun changeIcon(icon: AccountIcon) {
            _form.value = _form.value.copy(icon = icon)
        }

        fun changeGroup(group: String?) {
            _form.value = _form.value.copy(group = group)
        }

        /** Empties a form that a scan has filled, or the scanned key would show. What was typed stays. */
        fun startTyping() {
            if (!isFromScan) return
            isFromScan = false
            _form.value = AddForm()
            _errors.value = AddErrors()
        }

        /** Called with the text of every new QR code that is seen, until one is used. */
        fun onScanned(text: String) {
            if (_scan.value !is ScanState.Looking || isSaving) return
            when (val export = OtpMigrationParser.read(text)) {
                is MigrationRead.Batch -> onExportPart(export.batch)
                MigrationRead.Unreadable ->
                    keepLooking("This export can't be read", "Make a new one in the other app and scan it again.")
                MigrationRead.NotAnExport ->
                    when (val account = OtpAuthUri.read(text)) {
                        is OtpUriResult.Read -> fillForm(account.params)
                        is OtpUriResult.Refused -> _scan.value = problemFor(account.reason)
                    }
            }
        }

        /** Looks in a picture that was chosen. [read] gives its text, or null when it holds no QR code. */
        fun onPicture(read: suspend () -> String?) {
            viewModelScope.launch {
                val text = read()
                if (text != null) {
                    onScanned(text)
                } else {
                    keepLooking(
                        "There is no QR code in that picture",
                        "Choose one that shows the whole code, sharp and flat.",
                    )
                }
            }
        }

        /** The screen has acted on the result, or was closed. */
        fun scanHandled() {
            _scan.value = ScanState.Looking()
        }

        private fun keepLooking(
            title: String,
            details: String,
        ) {
            _scan.value = ScanState.Looking(title, details, isProblem = true)
        }

        private fun fillForm(params: OtpUriParams) {
            _form.value =
                AddForm(
                    service = params.issuer.orEmpty(),
                    account = params.label,
                    key = Base32.encode(params.secret).trimEnd('='),
                    settings = with(params) { CodeSettings(type, algorithm, digits, period, counter) },
                )
            _errors.value = AddErrors()
            isFromScan = true
            pastedKey = null
            _scan.value = ScanState.FormFilled
        }

        private fun onExportPart(batch: MigrationBatch) {
            when (val progress = exportParts.add(batch)) {
                is MigrationCollector.Progress.Waiting -> _scan.value = waitingFor(progress)
                is MigrationCollector.Progress.Complete -> import(progress)
            }
        }

        private fun import(export: MigrationCollector.Progress.Complete) {
            isSaving = true
            viewModelScope.launch {
                try {
                    // A picture is chosen in another app, which locks this one.
                    vaultRepository.awaitUnlocked()
                    val result = vaultRepository.addAccounts(export.accounts)
                    _scan.value = ScanState.Imported(ImportReport(result.added, result.alreadyThere, export.refused))
                } catch (
                    @Suppress("SwallowedException") e: VaultLockedException,
                ) {
                    keepLooking("Tessera locked first, so nothing was added", "Scan the export again.")
                } catch (
                    @Suppress("SwallowedException") e: IOException,
                ) {
                    keepLooking("The phone couldn't save, so nothing was added", "Is it full?")
                } finally {
                    isSaving = false
                }
            }
        }

        fun save() {
            // The form stays on screen for a moment after it is saved, and must not save again.
            if (isSaving || _isSaved.value) return
            isSaving = true
            viewModelScope.launch {
                try {
                    val errors = saveForm(_form.value)
                    _errors.value = errors ?: AddErrors()
                    _isSaved.value = errors == null
                } finally {
                    isSaving = false
                }
            }
        }

        /** What stopped it, or null once the account is saved. */
        @Suppress("ReturnCount")
        private suspend fun saveForm(form: AddForm): AddErrors? {
            val service = form.service.trim()
            val name = form.account.trim()
            if (service.isEmpty() && name.isEmpty()) return AddErrors(service = "Type the name of the service.")
            keyError(form.key)?.let { return AddErrors(key = it) }
            val account =
                Account(
                    id = UUID.randomUUID().toString(),
                    type = form.settings.type,
                    label = name,
                    issuer = service.takeIf { it.isNotEmpty() },
                    secret = Base32.decode(form.key),
                    algorithm = form.settings.algorithm,
                    digits = form.settings.digits,
                    period = form.settings.period,
                    counter = form.settings.counter,
                    icon = form.icon,
                    group = form.group,
                )
            account.problem()?.let {
                return if (it ==
                    OtpProblem.NO_KEY
                ) {
                    AddErrors(key = messageFor(it))
                } else {
                    AddErrors(settings = messageFor(it))
                }
            }
            return try {
                val same =
                    vaultRepository
                        .addAccounts(listOf(account))
                        .alreadyThere
                        .firstOrNull()
                        ?.sameAs
                if (same == null) {
                    pastedKey?.let(clipboard::forget)
                    null
                } else {
                    AddErrors(save = "This key is in Tessera already, as ${nameOf(same)}.")
                }
            } catch (
                @Suppress("SwallowedException") e: VaultLockedException,
            ) {
                AddErrors(save = "Tessera locked first. Press Save account again.")
            } catch (
                @Suppress("SwallowedException") e: IOException,
            ) {
                AddErrors(save = "The phone couldn't save the account. Is it full?")
            }
        }
    }
