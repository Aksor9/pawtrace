package org.pawtrace.core.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

/** Keeps a value in a DataStore as JSON. */
internal class JsonSerializer<T>(
    private val serializer: KSerializer<T>,
    override val defaultValue: T,
) : Serializer<T> {
    override suspend fun readFrom(input: InputStream): T =
        try {
            json.decodeFromString(serializer, input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Malformed JSON", e)
        }

    override suspend fun writeTo(
        t: T,
        output: OutputStream,
    ) = output.write(json.encodeToString(serializer, t).encodeToByteArray())

    private companion object {
        /** A file of a later version of the app may have more fields. */
        val json = Json { ignoreUnknownKeys = true }
    }
}
