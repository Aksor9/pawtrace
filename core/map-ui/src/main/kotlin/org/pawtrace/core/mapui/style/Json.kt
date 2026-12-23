package org.pawtrace.core.mapui.style

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Maps, lists, texts, numbers and booleans as JSON: styles and expressions are written with them. */
internal fun json(value: Any): JsonElement =
    when (value) {
        is JsonElement -> {
            value
        }

        is String -> {
            JsonPrimitive(value)
        }

        is Number -> {
            JsonPrimitive(value)
        }

        is Boolean -> {
            JsonPrimitive(value)
        }

        is Map<*, *> -> {
            JsonObject(
                value.entries.associate { (key, item) ->
                    key as String to json(requireNotNull(item))
                },
            )
        }

        is List<*> -> {
            JsonArray(value.map { json(requireNotNull(it)) })
        }

        else -> {
            throw IllegalArgumentException("${value::class} is not JSON")
        }
    }
