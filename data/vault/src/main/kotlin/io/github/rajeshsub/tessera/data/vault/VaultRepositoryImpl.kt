package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.crypto.KdfParams
import io.github.rajeshsub.tessera.core.crypto.VaultFormat
import io.github.rajeshsub.tessera.core.crypto.VaultKdf
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.model.problem
import io.github.rajeshsub.tessera.core.otp.HotpGenerator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Holds the open vault.
 *
 * [lock] is called from the main thread when the app leaves the screen, so it never waits: it
 * takes the open [Session] away at once, and work in progress notices. The key itself is wiped
 * only when no write is using it, because a key wiped during a write would encrypt the vault with
 * zeros.
 */
@Suppress("TooManyFunctions")
internal class VaultRepositoryImpl(
    private val storage: VaultStorage,
    private val kdfDerive: (CharArray, ByteArray, KdfParams) -> ByteArray = VaultKdf::derive,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : VaultRepository {
    private class Session(
        val key: ByteArray,
        val salt: ByteArray,
        val params: KdfParams,
    )

    private val work = Mutex()
    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    private val _isUnlocked = MutableStateFlow(false)

    override val accounts: StateFlow<List<Account>> = _accounts
    override val isUnlocked: StateFlow<Boolean> = _isUnlocked
    override val exists: Boolean get() = storage.exists()

    // Both guarded by stateLock, together with what the two flows above say.
    private val stateLock = Any()
    private var session: Session? = null
    private var timesLocked = 0

    private val keysToWipe = ConcurrentLinkedQueue<ByteArray>()

    private val _awaitsBackupPassphrase = MutableStateFlow(false)
    override val awaitsBackupPassphrase: StateFlow<Boolean> = _awaitsBackupPassphrase

    override suspend fun createVault(password: CharArray) {
        // Read before waiting for a turn, or a lock during the wait would go unnoticed.
        val startedAt = synchronized(stateLock) { timesLocked }
        exclusively {
            withContext(NonCancellable + ioDispatcher) {
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                val params = VaultKdf.PROD_PARAMS
                val key = kdfDerive(password, salt, params)
                storage.saveAccounts(key, salt, params, emptyList())
                open(Session(key, salt, params), emptyList(), startedAt)
            }
            Timber.d("Vault created")
        }
    }

    override suspend fun unlock(password: CharArray): UnlockResult {
        val startedAt = synchronized(stateLock) { timesLocked }
        return exclusively { withContext(ioDispatcher) { decrypt(password, startedAt) } }
    }

    @Suppress("ReturnCount")
    private fun decrypt(
        password: CharArray,
        startedAt: Int,
    ): UnlockResult {
        val header =
            runCatching { storage.readHeader().also { requireSane(it.params) } }.getOrElse {
                Timber.w(it, "Vault header unreadable")
                return UnlockResult.UNREADABLE
            }
        val key =
            runCatching { kdfDerive(password, header.salt, header.params) }.getOrElse {
                Timber.w(it, "Key derivation failed")
                return UnlockResult.FAILED
            }
        val accounts =
            runCatching { storage.readAndDecryptAccounts(key) }.getOrElse {
                key.fill(0)
                Timber.w(it, "Vault unlock failed")
                val isWrongKey = it is GeneralSecurityException
                return if (isWrongKey) UnlockResult.WRONG_PASSPHRASE else UnlockResult.UNREADABLE
            }
        val opened = open(Session(key, header.salt, header.params), accounts, startedAt)
        Timber.d("Vault unlocked: %b, %d accounts", opened, accounts.size)
        return if (opened) UnlockResult.UNLOCKED else UnlockResult.LOCKED_MEANWHILE
    }

    // The header isn't protected, so a damaged or hostile one could ask for all of the phone's memory.
    private fun requireSane(params: KdfParams) =
        require(
            params.mCostKibibytes in 8..MAX_KDF_KIBIBYTES &&
                params.tCostIterations in 1..MAX_KDF_ITERATIONS &&
                params.parallelism in 1..MAX_KDF_LANES,
        ) { "Implausible key derivation settings: $params" }

    /** Opens the vault, unless it was locked after the work on it had started. */
    private fun open(
        opened: Session,
        accounts: List<Account>,
        startedAt: Int,
    ): Boolean =
        synchronized(stateLock) {
            if (timesLocked != startedAt) {
                keysToWipe += opened.key
                return false
            }
            session?.let { keysToWipe += it.key }
            session = opened
            _accounts.value = accounts
            _isUnlocked.value = true
            _awaitsBackupPassphrase.value = false
            true
        }

    override fun lock() {
        synchronized(stateLock) {
            timesLocked++
            session?.let { keysToWipe += it.key }
            session = null
            _accounts.value = emptyList()
            _isUnlocked.value = false
        }
        wipeKeys()
        Timber.d("Vault locked")
    }

    override suspend fun addAccount(account: Account) {
        change { it + account }
        Timber.d("Account added: id=%s", account.id)
    }

    override suspend fun addAccounts(accounts: List<Account>): ImportCount {
        var added = 0
        change { existing ->
            val known = existing.mapTo(mutableSetOf(), ::identityOf)
            val (new, copies) = accounts.partition { known.add(identityOf(it)) }
            added = new.size
            // The higher counter is the later one, and a site refuses codes from an earlier one.
            val counters = copies.groupBy(::identityOf).mapValues { (_, same) -> same.maxOf { it.counter } }
            (existing + new).map { it.copy(counter = maxOf(it.counter, counters[identityOf(it)] ?: 0)) }
        }
        Timber.d("Accounts imported: %d of %d", added, accounts.size)
        return ImportCount(added = added, alreadyThere = accounts.size - added)
    }

    override suspend fun replaceWithBackup(backup: ByteArray): Boolean =
        exclusively {
            withContext(NonCancellable + ioDispatcher) {
                val isVault = runCatching { requireSane(VaultFormat.decode(backup).header.params) }.isSuccess
                if (isVault) {
                    storage.replaceWith(backup)
                    _awaitsBackupPassphrase.value = true
                    lock()
                }
                isVault
            }
        }

    override suspend fun updateAccount(account: Account) {
        change { list -> list.map { if (it.id == account.id) account else it } }
        Timber.d("Account updated: id=%s", account.id)
    }

    override suspend fun deleteAccount(id: String) {
        change { list -> list.filter { it.id != id } }
        Timber.d("Account deleted: id=%s", id)
    }

    override suspend fun advanceHotpCounter(id: String): String {
        // The counter is saved BEFORE the code is returned (RFC 4226 section 7.2)
        val saved =
            change { list ->
                val account = requireNotNull(list.find { it.id == id }) { "Account not found: $id" }
                require(account.type == OtpType.HOTP) { "Not an HOTP account: $id" }
                list.map { if (it.id == id) it.copy(counter = it.counter + 1) else it }
            }
        val account = saved.first { it.id == id }
        Timber.d("HOTP counter advanced: id=%s", id)
        return HotpGenerator.generate(account.secret, account.counter, account.digits, account.algorithm)
    }

    /**
     * Saves what [edit] makes of the accounts, then shows it. An account that can't make codes is
     * refused, unless it was in the vault already.
     */
    private suspend fun change(edit: (List<Account>) -> List<Account>): List<Account> =
        exclusively {
            val (current, before) = synchronized(stateLock) { session to _accounts.value }
            if (current == null) throw VaultLockedException()
            val after = edit(before)
            (after - before.toSet()).forEach { account ->
                require(account.problem() == null) { "Account can't make codes: ${account.problem()}" }
            }
            // Once started, the write and what is shown go together. A write that reached the disk but
            // not the memory would be undone by the next one.
            withContext(NonCancellable + ioDispatcher) {
                storage.saveAccounts(current.key, current.salt, current.params, after)
                synchronized(stateLock) {
                    if (session === current) _accounts.value = after
                }
            }
            after
        }

    /** Runs [block] with no other work on the vault going on, then wipes the keys nobody needs any more. */
    private suspend fun <T> exclusively(block: suspend () -> T): T =
        try {
            work.withLock { block() }
        } finally {
            wipeKeys()
        }

    private fun wipeKeys() {
        while (keysToWipe.isNotEmpty()) {
            // Busy: whoever is working wipes them when done.
            if (!work.tryLock()) return
            try {
                while (true) (keysToWipe.poll() ?: break).fill(0)
            } finally {
                work.unlock()
            }
        }
    }

    private companion object {
        const val MAX_KDF_KIBIBYTES = 262_144
        const val MAX_KDF_ITERATIONS = 20
        const val MAX_KDF_LANES = 16
    }

    private data class Identity(
        val issuer: String?,
        val label: String,
        val secret: List<Byte>,
        val rest: List<Any>,
    )

    private fun identityOf(account: Account) =
        with(account) { Identity(issuer, label, secret.asList(), listOf(type, algorithm, digits, period)) }
}
