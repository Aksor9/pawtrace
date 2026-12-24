package org.pawtrace.core.domain.json

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/**
 * Reads and writes the JSON documents that people edit by hand. It accepts no unknown keys, because
 * there they are typing mistakes, and it reports the field that is wrong.
 */
public object StrictJson {
    private const val WHOLE_DOCUMENT = "json"
    private val pathOfError = Regex("""at path:? \$\.?([\w.\[\]]+)""")
    private val unknownKey = Regex("""unknown key '([^']+)'""")

    private val json =
        Json {
            prettyPrint = true
            encodeDefaults = true
        }

    public fun <T> encode(
        serializer: KSerializer<T>,
        value: T,
    ): String = json.encodeToString(serializer, value)

    public fun <T> decode(
        serializer: KSerializer<T>,
        text: String,
    ): AppResult<T> =
        try {
            AppResult.Ok(json.decodeFromString(serializer, text))
        } catch (e: SerializationException) {
            AppResult.Err(AppError.InvalidInput(fieldOf(e)))
        }

    @OptIn(ExperimentalSerializationApi::class)
    private fun fieldOf(error: SerializationException): String {
        val message = error.message.orEmpty()
        return (error as? MissingFieldException)?.missingFields?.firstOrNull()
            ?: unknownKey.find(message)?.groupValues?.last()
            ?: pathOfError.find(message)?.groupValues?.last()
            ?: WHOLE_DOCUMENT
    }
}
