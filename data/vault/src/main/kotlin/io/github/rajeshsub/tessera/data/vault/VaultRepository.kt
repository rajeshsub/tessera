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

data class ImportResult(
    val added: Int,
    /** These were not added, because an account with the same key makes the same codes already. */
    val alreadyThere: List<AlreadyThere>,
)

data class AlreadyThere(
    val account: Account,
    /** The one in the vault. It may have another name. */
    val sameAs: Account,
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

    /** Adds all of [accounts] in one write, leaving out the ones whose key is there already. */
    suspend fun addAccounts(accounts: List<Account>): ImportResult

    /** Accounts in the bin make no codes, and go after [BIN_DAYS] days on which the vault was opened. */
    val bin: StateFlow<List<Account>>

    /** The account leaves [accounts] for [bin]. */
    suspend fun moveToBin(id: String)

    suspend fun restoreFromBin(id: String)

    /**
     * Puts [backup] in the place of the vault and locks it. False, with nothing changed, when it is
     * not a vault.
     */
    suspend fun replaceWithBackup(backup: ByteArray): Boolean

    suspend fun updateAccount(account: Account)

    /** For good, from the bin or from use. */
    suspend fun deleteAccount(id: String)

    /** Increments the HOTP counter, persists it atomically, then returns the new code. */
    suspend fun advanceHotpCounter(id: String): String
}

suspend fun VaultRepository.awaitUnlocked() {
    isUnlocked.first { it }
}

/** How long an account stays in the bin, in days on which the vault was opened. */
const val BIN_DAYS = 30
