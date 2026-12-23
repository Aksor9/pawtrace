package org.pawtrace.core.common

import java.util.Base64
import java.util.concurrent.atomic.AtomicReference

/** Replaces registered secrets (channel keys, API keys, PINs) with [MASK]. Thread-safe. */
public class SecretMasker {
    // Longest first, so a secret that contains another one is masked whole.
    private val secrets = AtomicReference<List<String>>(emptyList())

    public fun register(secret: String) {
        if (secret.isBlank()) return
        secrets.updateAndGet { known -> (known + secret).distinct().sortedByDescending(String::length) }
    }

    /** Registers the textual forms in which binary key material usually leaks: hex and Base64. */
    public fun register(secret: ByteArray) {
        val hex = secret.toHexString()
        register(hex)
        register(hex.uppercase())
        register(Base64.getEncoder().encodeToString(secret))
        register(Base64.getUrlEncoder().withoutPadding().encodeToString(secret))
    }

    public fun mask(text: String): String = secrets.get().fold(text) { masked, secret -> masked.replace(secret, MASK) }

    /** Never lists the secrets. */
    override fun toString(): String = "SecretMasker(${secrets.get().size} secrets)"

    public companion object {
        public const val MASK: String = "•••"
    }
}
