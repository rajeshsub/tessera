package io.github.rajeshsub.tessera.feature.vault.bin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.data.vault.BIN_DAYS
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class BinViewModel
    @Inject
    constructor(
        private val vaultRepository: VaultRepository,
    ) : ViewModel() {
        val accounts: StateFlow<List<Account>> = vaultRepository.bin

        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error

        /** The last day reads 1 and not 0. */
        fun daysLeft(account: Account): Int = (BIN_DAYS - (account.binStay?.days ?: 0)).coerceIn(1, BIN_DAYS)

        fun restore(account: Account) = change { vaultRepository.restoreFromBin(account.id) }

        fun delete(account: Account) = change { vaultRepository.deleteAccount(account.id) }

        private fun change(work: suspend () -> Unit) {
            viewModelScope.launch {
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
            }
        }
    }
