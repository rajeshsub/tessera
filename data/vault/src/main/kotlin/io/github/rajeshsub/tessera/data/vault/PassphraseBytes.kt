package io.github.rajeshsub.tessera.data.vault

import java.nio.ByteBuffer
import java.nio.CharBuffer

/**
 * A passphrase as UTF-8 and back, without a String that can't be wiped. The buffers that Java
 * encodes into are larger than the text, so only the part in use is copied and the rest is wiped.
 */
internal object PassphraseBytes {
    fun encode(passphrase: CharArray): ByteArray {
        val buffer = Charsets.UTF_8.encode(CharBuffer.wrap(passphrase))
        return ByteArray(buffer.remaining()).also {
            buffer.get(it)
            buffer.array().fill(0)
        }
    }

    fun decode(bytes: ByteArray): CharArray {
        val buffer = Charsets.UTF_8.decode(ByteBuffer.wrap(bytes))
        return CharArray(buffer.remaining()).also {
            buffer.get(it)
            buffer.array().fill(' ')
        }
    }
}
