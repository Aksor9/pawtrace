package org.pawtrace.core.domain.protocol

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/** The values of a profile one by one, as the user reads and writes them. The lists and the tables are JSON. */
public fun ProtocolProfile.toFields(): Map<String, String> = (json() - VERSION).mapValues { it.value.asText() }

/** A copy with another value, or [AppError.InvalidInput] if it is not valid there. */
public fun ProtocolProfile.withField(
    name: String,
    text: String,
): AppResult<ProtocolProfile> {
    val value = json()[name]?.read(text) ?: return AppResult.Err(AppError.InvalidInput(name))
    return ProtocolProfile.fromJson(JsonObject(json() + (name to value)).toString())
}

/** Another value of the same kind, or `null` if the [text] is not one. */
private fun JsonElement.read(text: String): JsonElement? =
    if (this is JsonPrimitive && isString) {
        JsonPrimitive(text.trim())
    } else {
        try {
            Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            null
        }
    }

private fun ProtocolProfile.json() = Json.parseToJsonElement(toJson()).jsonObject

private fun JsonElement.asText() = (this as? JsonPrimitive)?.contentOrNull ?: toString()

/** That of the document, which is not a value of the protocol. */
private const val VERSION = "schemaVersion"
