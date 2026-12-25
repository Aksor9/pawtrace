package org.pawtrace.core.common.codec

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Something that only its password opens, with what it takes to try one. */
public class SealedBytes(
    public val kdf: String,
    public val iterations: Int,
    public val salt: ByteArray,
    public val nonce: ByteArray,
    public val data: ByteArray,
) {
    /** Made in another way, or with so much work that the phone would seem to hang. */
    public val isUnknown: Boolean
        get() = kdf != PasswordCipher.KDF || iterations !in 1..PasswordCipher.MAX_ITERATIONS
}

/**
 * AES-GCM with a key made slowly from a password (RNF-SEC-04), so that trying many takes long. Both are part
 * of Java and of Android since version 8. Each call takes a while.
 *
 * @param keepsKey for the many parts of one file, that share the salt: only the first call takes long. Then it
 *   opens nothing with another salt. Use another one for each file, and never from two threads at once.
 */
public class PasswordCipher(
    private val random: SecureRandom = SecureRandom(),
    private val keepsKey: Boolean = false,
) {
    private var kept: PasswordKey? = null

    /** @param context what has to be the same to open it. It is not secret. */
    public fun seal(
        content: ByteArray,
        password: String,
        context: String,
    ): SealedBytes {
        val key = kept ?: keyOf(password, ByteArray(SALT_BYTES).also(random::nextBytes), ITERATIONS)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = key.cipher(Cipher.ENCRYPT_MODE, nonce, context)
        return SealedBytes(KDF, key.iterations, key.salt, nonce, cipher.doFinal(content))
    }

    /** `null` with another password, or if somebody has changed it: there is no way to tell them apart. */
    public fun open(
        sealed: SealedBytes,
        password: String,
        context: String,
    ): ByteArray? =
        try {
            val key = kept ?: keyOf(password, sealed.salt, sealed.iterations)
            val isItsKey = key.salt.contentEquals(sealed.salt) && key.iterations == sealed.iterations
            if (isItsKey) key.cipher(Cipher.DECRYPT_MODE, sealed.nonce, context).doFinal(sealed.data) else null
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            // Without a salt, or without a nonce.
            null
        }

    private fun keyOf(
        password: String,
        salt: ByteArray,
        iterations: Int,
    ): PasswordKey {
        // Each keyboard writes the same letter with an accent in its own way.
        val text = Normalizer.normalize(password, Normalizer.Form.NFC)
        val spec = PBEKeySpec(text.toCharArray(), salt, iterations, KEY_BITS)
        val key = SecretKeyFactory.getInstance(KDF_OF_JAVA).generateSecret(spec).encoded
        spec.clearPassword()
        return PasswordKey(SecretKeySpec(key, "AES"), salt, iterations).also { if (keepsKey) kept = it }
    }

    private class PasswordKey(
        val key: SecretKeySpec,
        val salt: ByteArray,
        val iterations: Int,
    ) {
        fun cipher(
            mode: Int,
            nonce: ByteArray,
            context: String,
        ): Cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, key, GCMParameterSpec(TAG_BITS, nonce))
                updateAAD(context.encodeToByteArray())
            }
    }

    public companion object {
        /** Shorter ones fall soon to who tries them all, although each one takes long. */
        public const val MIN_PASSWORD_LENGTH: Int = 8

        internal const val KDF = "PBKDF2-HMAC-SHA256"

        /** What OWASP recommends for this function (ADR-014). */
        private const val ITERATIONS = 600_000
        internal const val MAX_ITERATIONS = 5_000_000

        private const val KDF_OF_JAVA = "PBKDF2WithHmacSHA256"
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val SALT_BYTES = 16
        private const val NONCE_BYTES = 12
    }
}
