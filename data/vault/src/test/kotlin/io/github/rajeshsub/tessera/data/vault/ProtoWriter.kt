package io.github.rajeshsub.tessera.data.vault

import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64

/** Builds export links by field number, apart from the parser, so a swapped field can't hide in both. */
internal class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun number(
        field: Int,
        value: Long,
    ) = apply {
        varint((field shl 3).toLong())
        varint(value)
    }

    fun bytes(
        field: Int,
        value: ByteArray,
    ) = apply {
        varint((field shl 3 or 2).toLong())
        varint(value.size.toLong())
        out.write(value)
    }

    fun text(
        field: Int,
        value: String,
    ) = bytes(field, value.toByteArray())

    fun build(): ByteArray = out.toByteArray()

    private fun varint(value: Long) {
        var rest = value
        while (rest and 0x7F.inv() != 0L) {
            out.write((rest and 0x7F or 0x80).toInt())
            rest = rest ushr 7
        }
        out.write(rest.toInt())
    }
}

internal const val SHA1 = 1L
internal const val SHA256 = 2L
internal const val MD5 = 4L
internal const val SIX_DIGITS = 1L
internal const val EIGHT_DIGITS = 2L
internal const val HOTP = 1L
internal const val TOTP = 2L

@Suppress("LongParameterList")
internal fun exportEntry(
    name: String = "alice@example.org",
    issuer: String = "Example",
    key: ByteArray = "Hello!".toByteArray(),
    algorithm: Long = SHA1,
    digits: Long = SIX_DIGITS,
    type: Long = TOTP,
    counter: Long = 0,
): ByteArray =
    ProtoWriter()
        .bytes(1, key)
        .text(2, name)
        .text(3, issuer)
        .number(4, algorithm)
        .number(5, digits)
        .number(6, type)
        .number(7, counter)
        .build()

internal fun exportLink(
    vararg entries: ByteArray,
    size: Int = 1,
    index: Int = 0,
    id: Int = 77,
): String {
    val payload = ProtoWriter()
    entries.forEach { payload.bytes(1, it) }
    payload
        .number(2, 1)
        .number(3, size.toLong())
        .number(4, index.toLong())
        .number(5, id.toLong())
    return linkFor(payload.build())
}

internal fun linkFor(payload: ByteArray): String =
    "otpauth-migration://offline?data=" + URLEncoder.encode(Base64.getEncoder().encodeToString(payload), "UTF-8")
