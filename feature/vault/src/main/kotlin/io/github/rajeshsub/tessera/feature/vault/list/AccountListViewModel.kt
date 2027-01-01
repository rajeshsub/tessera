package io.github.rajeshsub.tessera.feature.vault.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.model.problem
import io.github.rajeshsub.tessera.core.model.subtitle
import io.github.rajeshsub.tessera.core.model.title
import io.github.rajeshsub.tessera.core.otp.TotpGenerator
import io.github.rajeshsub.tessera.data.vault.BIN_DAYS
import io.github.rajeshsub.tessera.data.vault.PrefsRepository
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.feature.vault.ui.LAST_SECONDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.Normalizer
import javax.inject.Inject

data class CodeRow(
    val account: Account,
    /** Empty for a counter-based account that hasn't been asked for one. */
    val code: String,
    /** The code that follows, in the last seconds of this one. */
    val nextCode: String? = null,
    val secondsLeft: Int = 0,
    val isCopied: Boolean = false,
    /** Saved by an earlier version, without a check. It shows a message in place of a code. */
    val isBroken: Boolean = false,
)

data class GroupTab(
    /** Null for all accounts. */
    val name: String?,
    val count: Int,
)

data class CodesState(
    /** False until the vault is open. Before that, no accounts doesn't mean that there are none. */
    val isReady: Boolean = false,
    val total: Int = 0,
    val rows: List<CodeRow> = emptyList(),
    /** Empty when no account is in a group. */
    val groups: List<GroupTab> = emptyList(),
    val group: String? = null,
    /** Null while nobody is searching. */
    val query: String? = null,
)

data class CodesMessage(
    val text: String,
    /** The account that Undo brings back. */
    val undoId: String? = null,
)

@HiltViewModel
class AccountListViewModel
    @Inject
    constructor(
        private val vaultRepository: VaultRepository,
        private val prefsRepository: PrefsRepository,
        private val clipboard: CodeClipboard,
    ) : ViewModel() {
        /** What was done on this screen. All of it goes when the vault is locked. */
        private data class View(
            val group: String? = null,
            val query: String? = null,
            val copiedId: String? = null,
            /** The codes that counter-based accounts have been asked for, by account. */
            val countedCodes: Map<String, String> = emptyMap(),
        )

        private val view = MutableStateFlow(View())

        val state: StateFlow<CodesState> =
            combine(
                vaultRepository.accounts,
                vaultRepository.isUnlocked,
                view,
                seconds(),
            ) { accounts, isOpen, view, now ->
                if (isOpen) stateOf(accounts, view, now) else CodesState()
            }.distinctUntilChanged()
                // Keeps no keys in memory for a screen that is gone.
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), CodesState())

        private val _message = MutableStateFlow<CodesMessage?>(null)
        val message: StateFlow<CodesMessage?> = _message
        private var clearing: Job? = null
        private var isCounting = false

        init {
            viewModelScope.launch {
                vaultRepository.isUnlocked.collect { isOpen -> if (!isOpen) view.value = View() }
            }
            viewModelScope.launch { announceBinned() }
        }

        /** The account's own page moves it to the bin, and this screen, which comes back, offers Undo. */
        private suspend fun announceBinned() {
            var before: Set<String>? = null
            combine(vaultRepository.isUnlocked, vaultRepository.bin) { isOpen, bin -> bin.takeIf { isOpen } }
                .collect { bin ->
                    val new = bin?.singleOrNull { account -> before?.let { account.id !in it } ?: false }
                    before = bin?.mapTo(mutableSetOf()) { it.id }
                    if (new != null) show("${new.title} is in the bin for $BIN_DAYS days.", undoId = new.id)
                }
        }

        private fun stateOf(
            accounts: List<Account>,
            view: View,
            now: Long,
        ): CodesState {
            val byGroup = accounts.groupingBy { it.group }.eachCount()
            val names = byGroup.keys.filterNotNull().sortedWith(String.CASE_INSENSITIVE_ORDER)
            val group = view.group.takeIf { it in names }
            val shown =
                when {
                    view.query != null -> accounts.filter { matches(it, view.query) }
                    group != null -> accounts.filter { it.group == group }
                    else -> accounts
                }
            return CodesState(
                isReady = true,
                total = accounts.size,
                rows = shown.map { rowOf(it, view, now) },
                groups =
                    if (names.isEmpty()) {
                        emptyList()
                    } else {
                        listOf(GroupTab(null, accounts.size)) + names.map { GroupTab(it, byGroup.getValue(it)) }
                    },
                group = group,
                query = view.query,
            )
        }

        private fun rowOf(
            account: Account,
            view: View,
            now: Long,
        ): CodeRow {
            val row = CodeRow(account, code = "", isCopied = account.id == view.copiedId)
            if (account.problem() != null) return row.copy(isBroken = true)
            if (account.type == OtpType.HOTP) return row.copy(code = view.countedCodes[account.id].orEmpty())
            val left = TotpGenerator.secondsRemaining(now, account.period)
            return row.copy(
                code = account.codeAt(now),
                nextCode = if (left <= LAST_SECONDS) account.codeAt(now + account.period) else null,
                secondsLeft = left,
            )
        }

        private fun Account.codeAt(seconds: Long) = TotpGenerator.generate(secret, seconds, digits, period, algorithm)

        fun openGroup(name: String?) = view.update { it.copy(group = name) }

        fun search(text: String) = view.update { it.copy(query = text) }

        fun stopSearch() = view.update { it.copy(query = null) }

        /** Copies the code that is shown. An account that counts makes its first one. */
        fun copyCode(row: CodeRow) {
            when {
                row.isBroken -> Unit
                row.code.isEmpty() -> newCode(row.account)
                else -> viewModelScope.launch { copy(row.account, row.code) }
            }
        }

        fun newCode(account: Account) {
            // A second press would use up a second code.
            if (isCounting) return
            isCounting = true
            change("No code was made") {
                val code =
                    try {
                        vaultRepository.advanceHotpCounter(account.id)
                    } finally {
                        isCounting = false
                    }
                view.update { it.copy(countedCodes = it.countedCodes + (account.id to code)) }
                copy(account, code)
            }
        }

        fun undo() {
            val id = _message.value?.undoId ?: return
            _message.value = null
            change("It is still in the bin") { vaultRepository.restoreFromBin(id) }
        }

        private suspend fun copy(
            account: Account,
            code: String,
        ) {
            val seconds = prefsRepository.clipboardTimeoutSeconds.first()
            clipboard.copy(code, clearAfterMs = seconds * 1_000L)
            view.update { it.copy(copiedId = account.id) }
            show("${account.title} code copied. It clears in $seconds seconds.")
        }

        private fun change(
            failure: String,
            work: suspend () -> Unit,
        ) {
            viewModelScope.launch {
                try {
                    work()
                } catch (
                    @Suppress("SwallowedException") e: VaultLockedException,
                ) {
                    show("$failure, because Tessera locked first.")
                } catch (
                    @Suppress("SwallowedException") e: IOException,
                ) {
                    show("$failure, because the phone couldn't save. Is it full?")
                }
            }
        }

        private fun show(
            text: String,
            undoId: String? = null,
        ) {
            _message.value = CodesMessage(text, undoId)
            clearing?.cancel()
            clearing =
                viewModelScope.launch {
                    delay(if (undoId == null) MESSAGE_MS else UNDO_MS)
                    _message.value = null
                    view.update { it.copy(copiedId = null) }
                }
        }

        fun lock() {
            vaultRepository.lock()
        }

        private companion object {
            const val MESSAGE_MS = 4_000L
            const val UNDO_MS = 10_000L

            /** The time in seconds, as each one begins. */
            fun seconds(): Flow<Long> =
                flow {
                    while (true) {
                        val now = System.currentTimeMillis()
                        emit(now / 1_000)
                        delay(1_000 - now % 1_000)
                    }
                }

            private val ACCENTS = Regex("\\p{M}+")

            private fun plain(text: String) =
                Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

            /** Every word that was typed is in one of the names, in any order. */
            fun matches(
                account: Account,
                query: String,
            ): Boolean {
                val names = plain("${account.title} ${account.subtitle}")
                return plain(query).split(' ').all { it in names }
            }
        }
    }
