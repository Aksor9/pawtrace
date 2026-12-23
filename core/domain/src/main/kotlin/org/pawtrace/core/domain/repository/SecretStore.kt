package org.pawtrace.core.domain.repository

import org.pawtrace.core.common.AppResult

/**
 * Channel keys, API keys, PINs and passwords. They live only here, encrypted, and never in logs, the
 * database, the settings or a backup (RNF-SEC-01).
 */
public interface SecretStore {
    /** `null` if there is none with this name. */
    public suspend fun read(name: SecretName): AppResult<Secret?>

    /** Replaces the previous one. */
    public suspend fun write(
        name: SecretName,
        secret: Secret,
    ): AppResult<Unit>

    /** Does nothing if it does not exist. */
    public suspend fun delete(name: SecretName): AppResult<Unit>
}

/** Name of a secret. It is not secret itself. */
@JvmInline
public value class SecretName(
    public val value: String,
) {
    init {
        require(value.isNotBlank()) { "Blank name" }
    }
}

/** A secret value. Reading it takes an explicit [reveal], and its text form never shows it. */
public class Secret(
    bytes: ByteArray,
) {
    private val content = bytes.copyOf()

    public constructor(text: String) : this(text.encodeToByteArray())

    public fun reveal(): ByteArray = content.copyOf()

    public fun revealText(): String = content.decodeToString()

    override fun equals(other: Any?): Boolean = other is Secret && content.contentEquals(other.content)

    override fun hashCode(): Int = content.contentHashCode()

    override fun toString(): String = "Secret(•••)"
}
