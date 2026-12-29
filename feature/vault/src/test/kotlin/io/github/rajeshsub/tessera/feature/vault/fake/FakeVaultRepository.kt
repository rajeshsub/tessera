package io.github.rajeshsub.tessera.feature.vault.fake

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.otp.HotpGenerator
import io.github.rajeshsub.tessera.data.vault.ImportCount
import io.github.rajeshsub.tessera.data.vault.UnlockResult
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeVaultRepository : VaultRepository {
    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    override val accounts: StateFlow<List<Account>> = _accounts

    private val _isUnlocked = MutableStateFlow(false)
    override val isUnlocked: StateFlow<Boolean> = _isUnlocked

    private var _exists = false
    override val exists: Boolean get() = _exists

    var unlockShouldSucceed = true
    val unlockCalls = mutableListOf<CharArray>()

    private val _awaitsBackupPassphrase = MutableStateFlow(false)
    override val awaitsBackupPassphrase: StateFlow<Boolean> = _awaitsBackupPassphrase

    /** The backups that were put in place of the vault. An empty one is refused, as a file that isn't a vault. */
    val restored = mutableListOf<ByteArray>()

    override suspend fun replaceWithBackup(backup: ByteArray): Boolean {
        changeFailure?.let { throw it }
        if (backup.isEmpty()) return false
        restored += backup
        _awaitsBackupPassphrase.value = true
        lock()
        return true
    }

    /** Set to make creating and unlocking wait until it is completed. */
    var hold: CompletableDeferred<Unit>? = null

    override suspend fun createVault(password: CharArray) {
        hold?.await()
        changeFailure?.let { throw it }
        _exists = true
        _isUnlocked.value = true
        unlockCalls.add(password)
    }

    var unlockFailure = UnlockResult.WRONG_PASSPHRASE

    override suspend fun unlock(password: CharArray): UnlockResult {
        unlockCalls.add(password)
        hold?.await()
        return if (unlockShouldSucceed) {
            _isUnlocked.value = true
            UnlockResult.UNLOCKED
        } else {
            unlockFailure
        }
    }

    override fun lock() {
        _isUnlocked.value = false
        _accounts.value = emptyList()
    }

    /** Set to make every change fail, as when the vault locks or the phone is full. */
    var changeFailure: Exception? = null

    override suspend fun addAccounts(accounts: List<Account>): ImportCount {
        changeFailure?.let { throw it }
        _accounts.value = _accounts.value + accounts
        return ImportCount(added = accounts.size, alreadyThere = 0)
    }

    override suspend fun addAccount(account: Account) {
        changeFailure?.let { throw it }
        _accounts.value = _accounts.value + account
    }

    override suspend fun updateAccount(account: Account) {
        changeFailure?.let { throw it }
        _accounts.value = _accounts.value.map { if (it.id == account.id) account else it }
    }

    override suspend fun deleteAccount(id: String) {
        changeFailure?.let { throw it }
        _accounts.value = _accounts.value.filter { it.id != id }
    }

    override suspend fun advanceHotpCounter(id: String): String {
        changeFailure?.let { throw it }
        val idx = _accounts.value.indexOfFirst { it.id == id }
        require(idx >= 0)
        val account = _accounts.value[idx]
        require(account.type == OtpType.HOTP)
        val newCounter = account.counter + 1
        _accounts.value = _accounts.value.toMutableList().also { it[idx] = account.copy(counter = newCounter) }
        return HotpGenerator.generate(account.secret, newCounter, account.digits, account.algorithm)
    }

    fun seed(accounts: List<Account>) {
        _accounts.value = accounts
    }

    fun setExists(v: Boolean) {
        _exists = v
    }
}
