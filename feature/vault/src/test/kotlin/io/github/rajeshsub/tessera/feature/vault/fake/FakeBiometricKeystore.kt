package io.github.rajeshsub.tessera.feature.vault.fake

import io.github.rajeshsub.tessera.data.vault.BiometricKeystore
import io.github.rajeshsub.tessera.data.vault.PassphraseDue
import java.io.File
import java.security.InvalidKeyException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class FakeBiometricKeystore(
    private var enrolled: Boolean = false,
    /** False once the phone has thrown the key away. */
    var hasKey: Boolean = true,
) : BiometricKeystore(File("unused")) {
    override fun isEnrolled() = enrolled

    override fun deleteEnrollment() {
        enrolled = false
    }

    override fun getDecryptCipher(): Cipher {
        if (!hasKey) throw InvalidKeyException("Key permanently invalidated")
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(16), "AES"), SecureRandom())
        }
    }

    override fun decryptPassword(cipher: Cipher): CharArray = "kept".toCharArray()

    override fun saveEncryptedPassword(
        cipher: Cipher,
        password: CharArray,
    ) {
        enrolled = true
    }
}

/** Typed a moment ago, unless [isDue]. */
fun passphraseDue(isDue: Boolean = false): PassphraseDue =
    PassphraseDue(File.createTempFile("typed", null).apply { deleteOnExit() }) { 1 }.apply { if (!isDue) typed() }
