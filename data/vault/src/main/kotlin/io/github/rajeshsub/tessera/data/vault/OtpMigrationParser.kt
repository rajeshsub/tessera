package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountNames
import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpType
import java.net.URLDecoder
import java.util.Base64
import java.util.UUID

/** One QR code of a Google Authenticator export. A large export is spread over [size] of them. */
data class MigrationBatch(
    val id: Int,
    val index: Int,
    val size: Int,
    val accounts: List<Account>,
    val refused: List<RefusedEntry>,
)

/** An entry of an export that can't become an account. */
data class RefusedEntry(
    val name: String,
    val reason: RefusedReason,
)

enum class RefusedReason {
    NO_KEY,
    ALGORITHM,
    DIGITS,
    TYPE,
    COUNTER,
}

sealed interface MigrationRead {
    data object NotAnExport : MigrationRead

    data object Unreadable : MigrationRead

    data class Batch(
        val batch: MigrationBatch,
    ) : MigrationRead
}

/**
 * Parses `otpauth-migration://` QR codes exported by Google Authenticator.
 * Uses a hand-rolled proto3 subset (varints + length-delimited) to avoid a
 * full protobuf-lite dependency.
 *
 * The layout is Google's own and undocumented. Payload: 1 accounts, 2 version, 3 batch size,
 * 4 batch index, 5 batch id. Account: 1 key, 2 name, 3 issuer, 4 algorithm, 5 digits, 6 type,
 * 7 counter.
 */
object OtpMigrationParser {
    private const val SCHEME = "otpauth-migration://"
    private const val MAX_PARTS = 100

    fun read(url: String): MigrationRead {
        if (!url.startsWith(SCHEME, ignoreCase = true)) return MigrationRead.NotAnExport
        return try {
            // A plus sign is part of Base64 here, not a space.
            val data = url.substringAfter("data=", "").substringBefore('&').replace("+", "%2B")
            val bytes = Base64.getDecoder().decode(URLDecoder.decode(data, "UTF-8"))
            MigrationRead.Batch(parsePayload(bytes))
        } catch (
            @Suppress("SwallowedException") e: IllegalArgumentException,
        ) {
            MigrationRead.Unreadable
        }
    }

    private fun parsePayload(bytes: ByteArray): MigrationBatch {
        val accounts = mutableListOf<Account>()
        val refused = mutableListOf<RefusedEntry>()
        var size = 1
        var index = 0
        var id = 0
        ProtoReader(bytes).forEachField { field, wireType ->
            when {
                field == 1 && wireType == WIRE_BYTES -> {
                    val raw = parseAccount(readBytes())
                    val reason = raw.refusal()
                    if (reason ==
                        null
                    ) {
                        accounts += raw.toAccount()
                    } else {
                        refused += RefusedEntry(raw.displayName(), reason)
                    }
                }
                field == 3 && wireType == WIRE_VARINT -> size = readVarint().toInt()
                field == 4 && wireType == WIRE_VARINT -> index = readVarint().toInt()
                field == 5 && wireType == WIRE_VARINT -> id = readVarint().toInt()
                else -> skip(wireType)
            }
        }
        require(accounts.isNotEmpty() || refused.isNotEmpty()) { "An export without accounts" }
        require(size in 1..MAX_PARTS && index in 0 until size) { "Part $index of $size" }
        return MigrationBatch(id, index, size, accounts, refused)
    }

    // One flat branch per field, so the numbers can be read against the layout above.
    @Suppress("CyclomaticComplexMethod")
    private fun parseAccount(bytes: ByteArray): RawAccount {
        val raw = RawAccount()
        ProtoReader(bytes).forEachField { field, wireType ->
            when {
                field == 1 && wireType == WIRE_BYTES -> raw.key = readBytes()
                field == 2 && wireType == WIRE_BYTES -> raw.name = String(readBytes(), Charsets.UTF_8)
                field == 3 && wireType == WIRE_BYTES -> raw.issuer = String(readBytes(), Charsets.UTF_8)
                field == 4 && wireType == WIRE_VARINT -> raw.algorithm = readVarint()
                field == 5 && wireType == WIRE_VARINT -> raw.digits = readVarint()
                field == 6 && wireType == WIRE_VARINT -> raw.type = readVarint()
                field == 7 && wireType == WIRE_VARINT -> raw.counter = readVarint()
                else -> skip(wireType)
            }
        }
        return raw
    }

    private class RawAccount {
        var key = ByteArray(0)
        var name = ""
        var issuer = ""
        var algorithm = 0L
        var digits = 0L
        var type = 0L
        var counter = 0L

        fun refusal(): RefusedReason? =
            when {
                key.isEmpty() -> RefusedReason.NO_KEY
                algorithm !in ALGORITHMS -> RefusedReason.ALGORITHM
                digits !in DIGITS -> RefusedReason.DIGITS
                type !in TYPES -> RefusedReason.TYPE
                counter < 0 -> RefusedReason.COUNTER
                else -> null
            }

        fun toAccount(): Account {
            val names = AccountNames.of(name, issuer)
            return Account(
                id = UUID.randomUUID().toString(),
                type = TYPES.getValue(type),
                label = names.account,
                issuer = names.service.takeIf { it.isNotEmpty() },
                secret = key,
                algorithm = ALGORITHMS.getValue(algorithm),
                digits = DIGITS.getValue(digits),
                period = 30,
                counter = counter,
            )
        }

        fun displayName() = name.ifEmpty { issuer.ifEmpty { "Unnamed" } }
    }

    // Zero is what the format sends for "not set". Google's defaults are SHA1 and 6 digits; the type has none.
    private val ALGORITHMS =
        mapOf(0L to OtpAlgorithm.SHA1, 1L to OtpAlgorithm.SHA1, 2L to OtpAlgorithm.SHA256, 3L to OtpAlgorithm.SHA512)
    private val DIGITS = mapOf(0L to 6, 1L to 6, 2L to 8)
    private val TYPES = mapOf(1L to OtpType.HOTP, 2L to OtpType.TOTP)
}

private const val WIRE_VARINT = 0
private const val WIRE_FIXED64 = 1
private const val WIRE_BYTES = 2
private const val WIRE_FIXED32 = 5

/** Reads one message. Every step moves forward or throws [IllegalArgumentException], so it always ends. */
@Suppress("MagicNumber")
private class ProtoReader(
    private val bytes: ByteArray,
) {
    private var pos = 0

    fun forEachField(onField: ProtoReader.(field: Int, wireType: Int) -> Unit) {
        while (pos < bytes.size) {
            val tag = readVarint()
            onField((tag ushr 3).toInt(), (tag and 0x7).toInt())
        }
    }

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            require(pos < bytes.size && shift < 70) { "Broken number at $pos" }
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
    }

    fun readBytes(): ByteArray {
        val length = readVarint()
        val start = pos
        advance(length)
        return bytes.copyOfRange(start, pos)
    }

    fun skip(wireType: Int) {
        when (wireType) {
            WIRE_VARINT -> readVarint()
            WIRE_FIXED64 -> advance(8)
            WIRE_BYTES -> advance(readVarint())
            WIRE_FIXED32 -> advance(4)
            else -> throw IllegalArgumentException("Unknown wire type $wireType")
        }
    }

    private fun advance(length: Long) {
        require(length in 0..(bytes.size - pos).toLong()) { "Broken length at $pos" }
        pos += length.toInt()
    }
}
