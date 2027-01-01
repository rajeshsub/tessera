package io.github.rajeshsub.tessera.feature.vault.account

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.OtpProblem
import io.github.rajeshsub.tessera.core.model.names
import io.github.rajeshsub.tessera.core.model.problem
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.data.vault.awaitUnlocked
import io.github.rajeshsub.tessera.feature.vault.icons.OwnPicture
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountDetails
import io.github.rajeshsub.tessera.feature.vault.ui.CodeSettings
import io.github.rajeshsub.tessera.feature.vault.ui.groupsOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** One account's page. Each change is saved by itself. */
@HiltViewModel
class AccountViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val vaultRepository: VaultRepository,
    ) : ViewModel() {
        private val accountId: String = checkNotNull(savedStateHandle[AccountDetails::accountId.name])

        /** Null while the vault is locked. */
        val account: StateFlow<Account?> =
            vaultRepository.accounts
                .map { list -> list.find { it.id == accountId } }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        val groups: StateFlow<List<String>> =
            vaultRepository.accounts
                .map { list -> groupsOf(list.map { it.group }) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        /** Why the last change wasn't saved. */
        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error

        private val _isInBin = MutableStateFlow(false)
        val isInBin: StateFlow<Boolean> = _isInBin
        private var isMoving = false

        val ownPicture = OwnPicture(viewModelScope, ::changeIcon)

        /** What is wrong with a new service name, or null when it can be used. */
        fun problemWithService(name: String): String? {
            val otherName =
                account.value
                    ?.names
                    ?.account
                    .orEmpty()
            return if (name.isEmpty() && otherName.isEmpty()) "Type the name of the service." else null
        }

        fun problemWithAccountName(name: String): String? {
            val service =
                account.value
                    ?.names
                    ?.service
                    .orEmpty()
            return if (name.isEmpty() && service.isEmpty()) "Type a name, or the name of the service." else null
        }

        fun problemWith(settings: CodeSettings): OtpProblem? = account.value?.with(settings)?.problem()

        fun changeService(name: String) =
            change { it.copy(issuer = name.trim().takeIf(String::isNotEmpty), label = it.names.account) }

        fun changeAccountName(name: String) =
            change { it.copy(issuer = it.names.service.takeIf(String::isNotEmpty), label = name.trim()) }

        fun changeGroup(group: String?) = change { it.copy(group = group) }

        /** A picture is chosen in another app, which locks this one, so this waits until it is open again. */
        fun changeIcon(icon: AccountIcon) {
            change { it.copy(icon = icon) }
        }

        fun changeSettings(settings: CodeSettings) = change { it.with(settings) }

        fun moveToBin() {
            // The page stays for a moment after it is done, and must not do it again.
            if (isMoving) return
            isMoving = true
            viewModelScope.launch {
                _isInBin.value = saves { vaultRepository.moveToBin(accountId) }
                isMoving = _isInBin.value
            }
        }

        private fun change(edit: (Account) -> Account) {
            viewModelScope.launch {
                vaultRepository.awaitUnlocked()
                val before = vaultRepository.accounts.value.find { it.id == accountId } ?: return@launch
                saves { vaultRepository.updateAccount(edit(before)) }
            }
        }

        private suspend fun saves(work: suspend () -> Unit): Boolean {
            _error.value =
                try {
                    work()
                    null
                } catch (
                    @Suppress("SwallowedException") e: VaultLockedException,
                ) {
                    "Tessera locked first. Nothing was changed."
                } catch (
                    @Suppress("SwallowedException") e: IOException,
                ) {
                    "The phone couldn't save the change. Is it full?"
                }
            return _error.value == null
        }
    }

private fun Account.with(settings: CodeSettings) =
    copy(
        type = settings.type,
        algorithm = settings.algorithm,
        digits = settings.digits,
        period = settings.period,
        counter = settings.counter,
    )

internal val Account.settings: CodeSettings get() = CodeSettings(type, algorithm, digits, period, counter)
