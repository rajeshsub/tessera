package io.github.rajeshsub.tessera.feature.vault.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.model.problem
import io.github.rajeshsub.tessera.core.otp.TotpGenerator
import io.github.rajeshsub.tessera.data.vault.PrefsRepository
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class AccountListItem(
    val account: Account,
    val currentCode: String,
    val secondsRemaining: Int,
    val isRevealed: Boolean,
    /** Saved by an earlier version, without a check. It shows a message in place of a code. */
    val isBroken: Boolean = false,
)

@HiltViewModel
class AccountListViewModel
    @Inject
    constructor(
        val vaultRepository: VaultRepository,
        private val prefsRepository: PrefsRepository,
        private val clipboard: CodeClipboard,
    ) : ViewModel() {
        sealed interface UiEffect {
            data class ShowSnackbar(
                val message: String,
            ) : UiEffect
        }

        private val _items = MutableStateFlow<List<AccountListItem>>(emptyList())
        val items: StateFlow<List<AccountListItem>> = _items

        private val _effects = Channel<UiEffect>(capacity = Channel.BUFFERED)
        val effects = _effects.receiveAsFlow()

        val isUnlocked: StateFlow<Boolean> =
            vaultRepository.isUnlocked
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

        private val revealedIds = mutableSetOf<String>()

        init {
            viewModelScope.launch {
                vaultRepository.accounts.collect { accounts ->
                    rebuildItems(accounts)
                }
            }
            viewModelScope.launch {
                vaultRepository.isUnlocked.collect { unlocked -> if (!unlocked) revealedIds.clear() }
            }
            // Live countdown ticker. Gated on UI subscription so it only runs while
            // the list is observed; without subscribers it stays idle (and unit tests
            // that merely read items.value do not spin runTest's scheduler forever).
            viewModelScope.launch {
                _items.subscriptionCount
                    .map { it > 0 }
                    .distinctUntilChanged()
                    .collectLatest { hasSubscribers ->
                        while (hasSubscribers) {
                            rebuildItems(vaultRepository.accounts.value)
                            delay(TICK_MS)
                        }
                    }
            }
        }

        private fun rebuildItems(accounts: List<Account>) {
            val nowSec = System.currentTimeMillis() / 1_000L
            _items.value = accounts.map { itemFor(it, nowSec) }
        }

        private fun itemFor(
            account: Account,
            nowSec: Long,
        ): AccountListItem {
            val isBroken = account.problem() != null
            val showsCode = !isBroken && account.type == OtpType.TOTP
            return AccountListItem(
                account = account,
                currentCode =
                    if (showsCode) {
                        TotpGenerator.generate(
                            account.secret,
                            nowSec,
                            account.digits,
                            account.period,
                            account.algorithm,
                        )
                    } else {
                        ""
                    },
                secondsRemaining = if (showsCode) TotpGenerator.secondsRemaining(nowSec, account.period) else 0,
                isRevealed = account.id in revealedIds,
                isBroken = isBroken,
            )
        }

        fun toggleReveal(accountId: String) {
            if (accountId in revealedIds) {
                revealedIds.remove(accountId)
            } else {
                revealedIds.add(accountId)
            }
            rebuildItems(vaultRepository.accounts.value)
        }

        fun copyCode(accountId: String) {
            val item = _items.value.find { it.account.id == accountId } ?: return
            if (item.account.type == OtpType.HOTP) {
                advanceHotp(accountId)
            } else {
                viewModelScope.launch { copy(item.currentCode) }
            }
        }

        fun advanceHotp(accountId: String) {
            change("No code was made") {
                val code = vaultRepository.advanceHotpCounter(accountId)
                revealedIds.add(accountId)
                rebuildItems(vaultRepository.accounts.value)
                copy(code)
            }
        }

        fun deleteAccount(accountId: String) {
            change("Nothing was deleted") { vaultRepository.deleteAccount(accountId) }
        }

        private suspend fun copy(code: String) {
            val seconds = prefsRepository.clipboardTimeoutSeconds.first()
            clipboard.copy(code, clearAfterMs = seconds * 1_000L)
            _effects.send(UiEffect.ShowSnackbar("Code copied - clears in ${seconds}s"))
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
                    _effects.send(UiEffect.ShowSnackbar("$failure, because Tessera locked first."))
                } catch (
                    @Suppress("SwallowedException") e: IOException,
                ) {
                    _effects.send(UiEffect.ShowSnackbar("$failure, because the phone couldn't save. Is it full?"))
                }
            }
        }

        fun lock() {
            vaultRepository.lock()
        }

        private companion object {
            const val TICK_MS = 200L
        }
    }
