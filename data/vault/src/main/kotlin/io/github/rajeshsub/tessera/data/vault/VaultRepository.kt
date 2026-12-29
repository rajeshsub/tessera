package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.model.Account
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/** Thrown when the vault is locked, or was locked before a change could be saved. */
class VaultLockedException : IllegalStateException("Vault is locked")

enum class UnlockResult {
    UNLOCKED,
    WRONG_PASSPHRASE,

    /** The file itself can't be read, whatever the passphrase. */
    UNREADABLE,

    /** The passphrase couldn't be worked on, most likely for lack of memory. Says nothing about the file. */
    FAILED,

    /** The vault was locked again while it was being opened, so it stays locked. */
    LOCKED_MEANWHILE,
}

data class ImportCount(
    val added: Int,
    val alreadyThere: Int,
)

interface VaultRepository {
    val accounts: StateFlow<List<Account>>
    val isUnlocked: StateFlow<Boolean>
    val exists: Boolean

    /** True from the moment a backup has taken the vault's place until that backup is unlocked. */
    val awaitsBackupPassphrase: StateFlow<Boolean>

    /** Creates an empty vault. It is open afterwards unless [lock] was called meanwhile. */
    suspend fun createVault(password: CharArray)

    suspend fun unlock(password: CharArray): UnlockResult

    fun lock()

    suspend fun addAccount(account: Account)

    /** Adds all of [accounts] in one write, leaving out the ones that are there already under the same name. */
    suspend fun addAccounts(accounts: List<Account>): ImportCount

    /**
     * Puts [backup] in the place of the vault and locks it. False, with nothing changed, when it is
     * not a vault.
     */
    suspend fun replaceWithBackup(backup: ByteArray): Boolean

    suspend fun updateAccount(account: Account)

    suspend fun deleteAccount(id: String)

    /** Increments the HOTP counter, persists it atomically, then returns the new code. */
    suspend fun advanceHotpCounter(id: String): String
}

suspend fun VaultRepository.awaitUnlocked() {
    isUnlocked.first { it }
}
