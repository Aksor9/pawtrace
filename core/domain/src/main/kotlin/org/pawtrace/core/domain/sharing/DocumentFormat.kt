package org.pawtrace.core.domain.sharing

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.codec.DocumentLimits
import org.pawtrace.core.common.codec.PasswordCipher
import org.pawtrace.core.common.codec.SealedBytes
import org.pawtrace.core.common.codec.deflated
import org.pawtrace.core.common.codec.inflated
import org.pawtrace.core.common.flatMap
import kotlin.io.encoding.Base64

/**
 * A kind of JSON document that the app gives to the user and takes back (ADR-014). It says what it is and
 * its [version], and the rest can have a password.
 */
internal class DocumentFormat<T>(
    private val name: String,
    private val version: Int,
    private val serializer: KSerializer<T>,
    private val cipher: PasswordCipher = PasswordCipher(),
    private val maxBytes: Int = DocumentLimits.group,
) {
    /** @param password `null` if anyone can read it. */
    fun write(
        content: T,
        password: String?,
    ): String {
        val envelope =
            if (password == null) {
                Envelope(name, version, content = Json.encodeToJsonElement(serializer, content))
            } else {
                val plain = Json.encodeToString(serializer, content).encodeToByteArray().deflated()
                Envelope(name, version, sealed = SealedJson(cipher.seal(plain, password, contextOf(version))))
            }
        return Json.encodeToString(envelope)
    }

    fun read(
        text: String,
        password: String?,
    ): AppResult<T> =
        envelopeOf(text).flatMap { envelope ->
            when {
                envelope.format != name -> UNREADABLE
                envelope.version > version -> AppResult.Err(AppError.DocumentTooNew)
                envelope.content != null -> decode { tolerant.decodeFromJsonElement(serializer, envelope.content) }
                envelope.sealed == null -> UNREADABLE
                else -> decode { envelope.sealed.toBytes() }.flatMap { open(it, password, contextOf(envelope.version)) }
            }
        }

    private fun open(
        sealed: SealedBytes,
        password: String?,
        context: String,
    ): AppResult<T> =
        when {
            sealed.isUnknown -> UNREADABLE
            password.isNullOrEmpty() -> AppResult.Err(AppError.PasswordNeeded)
            else -> cipher.open(sealed, password, context)?.let(::contentOf) ?: AppResult.Err(AppError.WrongPassword)
        }

    private fun contentOf(plain: ByteArray): AppResult<T> =
        plain.inflated(maxBytes)?.let { text ->
            decode { tolerant.decodeFromString(serializer, text.decodeToString()) }
        } ?: UNREADABLE

    /** What is outside the password can not be changed either. */
    private fun contextOf(version: Int) = "$name $version"

    private fun envelopeOf(text: String): AppResult<Envelope> =
        if (text.length > maxBytes) UNREADABLE else decode { tolerant.decodeFromString<Envelope>(text) }

    private fun <R> decode(action: () -> R): AppResult<R> =
        try {
            AppResult.Ok(action())
        } catch (_: SerializationException) {
            UNREADABLE
        } catch (_: IllegalArgumentException) {
            UNREADABLE
        }

    /** Either the [content] or what a password hides. */
    @Serializable
    private class Envelope(
        val format: String,
        val version: Int,
        val content: JsonElement? = null,
        val sealed: SealedJson? = null,
    )

    /** The bytes are in Base64. */
    @Serializable
    private class SealedJson(
        val kdf: String,
        val iterations: Int,
        val salt: String,
        val nonce: String,
        val data: String,
    ) {
        constructor(sealed: SealedBytes) : this(
            sealed.kdf,
            sealed.iterations,
            Base64.encode(sealed.salt),
            Base64.encode(sealed.nonce),
            Base64.encode(sealed.data),
        )

        fun toBytes() = SealedBytes(kdf, iterations, Base64.decode(salt), Base64.decode(nonce), Base64.decode(data))
    }

    private companion object {
        val UNREADABLE = AppResult.Err(AppError.DocumentUnreadable)

        /** The next versions can add something, and this one goes on without it. */
        val tolerant = Json { ignoreUnknownKeys = true }
    }
}

/** The model refuses what makes no sense. */
internal inline fun <T, R> AppResult<T>.toModel(convert: (T) -> R): AppResult<R> =
    flatMap { json ->
        try {
            AppResult.Ok(convert(json))
        } catch (_: IllegalArgumentException) {
            AppResult.Err(AppError.DocumentUnreadable)
        }
    }
