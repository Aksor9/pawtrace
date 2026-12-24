package org.pawtrace.core.mesh.protocol

import com.squareup.wire.FieldEncoding
import com.squareup.wire.Message
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import org.junit.Test
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.BluetoothConfig
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.HardwareModel
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.User
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RedactionTest {
    /** Also those that a new version of the protocol adds: then this test says which ones are new. */
    @Test
    fun `no text and no bytes of a node stay, except the ones that say nothing about its owner`() {
        val kept = secretIn(FromRadio::class.java).filter { (_, message) -> SECRET in message.withoutSecrets() }
        assertEquals(
            setOf(
                "config.device.tzdef",
                "metadata.firmware_version",
                "my_info.pio_env",
                "node_info.user.id",
            ),
            kept.map { (path, _) -> path }.toSet(),
        )
    }

    @Test
    fun `no packet keeps what it says`() {
        val contents =
            secretIn(User::class.java).filter { (path, _) -> path != "id" } +
                secretIn(Position::class.java) +
                secretIn(Telemetry::class.java) +
                ("" to Data.Builder().apply { payload = SECRET }.build())
        for (port in PortNum.entries) {
            for ((path, content) in contents) {
                val message = received(port, content)
                assertEquals(false, SECRET in message.withoutSecrets(), "$port $path")
            }
            assertEquals(false, SECRET in received(port, SECRET).withoutSecrets(), "$port")
        }
    }

    @Test
    fun `the PIN goes away with the rest of the Bluetooth settings`() {
        val bluetooth = BluetoothConfig.Builder().apply { fixed_pin = 482_913 }.build()
        val message = fromRadio { config = Config.Builder().apply { this.bluetooth = bluetooth }.build() }
        assertNull(message.withoutSecrets())
    }

    @Test
    fun `everyone is in the same place, and without a place it is still so`() {
        val hidden = Position.ADAPTER.decode(redacted(PortNum.POSITION_APP, Fixtures.position { altitude = 1834 }))
        assertEquals(listOf(426_500_000, 5_100_000, 1834), hidden.run { listOf(latitude_i, longitude_i, altitude) })
        val none = Position.Builder().apply { sats_in_view = 3 }.build()
        assertEquals(none, Position.ADAPTER.decode(redacted(PortNum.POSITION_APP, none)))
    }

    @Test
    fun `a node keeps its number and its model, with the name of a new one`() {
        val luna =
            Fixtures.luna
                .newBuilder()
                .apply { id = "!7c5a1101" }
                .build()
        val hidden = User.ADAPTER.decode(redacted(PortNum.NODEINFO_APP, luna))
        assertEquals("!7c5a1101" to HardwareModel.TRACKER_T1000_E, hidden.id to hidden.hw_model)
        assertEquals("Meshtastic 1101" to "1101", hidden.long_name to hidden.short_name)
    }

    @Test
    fun `a channel says which kind of key it has`() {
        fun safe(key: ByteString) =
            fromRadio { channel = channelOf(1, "Pack", key) }.withoutSecrets()?.channel?.settings
        assertEquals("channel 1" to ByteString.of(1), safe(ByteString.of(1))?.run { name to psk })
        assertEquals(ByteString.of(*ByteArray(32)), safe("this is a key of the tests only!".encodeUtf8())?.psk)
    }

    private fun redacted(
        port: PortNum,
        content: Message<*, *>,
    ): ByteString = checkNotNull(received(port, content).withoutSecrets()?.packet?.decoded).payload

    private fun received(
        port: PortNum,
        content: Message<*, *>,
    ) = received(port, content.encodeByteString())

    private fun received(
        port: PortNum,
        content: ByteString,
    ) = fromRadio {
        val data =
            Data
                .Builder()
                .apply {
                    portnum = port
                    payload = content
                }.build()
        packet = MeshPacket.Builder().apply { decoded = data }.build()
    }

    private operator fun FromRadio?.contains(text: ByteString) = this != null && encodeByteString().indexOf(text) >= 0

    /**
     * One message of this [type] for each of its texts, with the path to it, and one more with a field that
     * does not exist yet (`?`). The rest of its fields are empty.
     */
    private fun <M : Message<*, *>> secretIn(
        type: Class<M>,
        depth: Int = 0,
    ): List<Pair<String, M>> {
        val builder = Class.forName("${type.name}\$Builder")

        fun build(fill: (Message.Builder<*, *>) -> Unit): M {
            val filled = builder.getDeclaredConstructor().newInstance() as Message.Builder<*, *>
            fill(filled)
            return type.cast(filled.build())!!
        }
        val unknown = "?" to build { it.addUnknownField(NEW_FIELD, FieldEncoding.LENGTH_DELIMITED, SECRET) }
        val fields = builder.declaredFields.filter { Modifier.isPublic(it.modifiers) }
        return fields.flatMap { field ->
            val values =
                if (List::class.java.isAssignableFrom(field.type)) {
                    secretsOf(field.genericType.item(), depth).map { (path, value) -> path to listOf(value) }
                } else {
                    secretsOf(field.type, depth)
                }
            values.map { (path, value) ->
                listOf(field.name, path).filter { it.isNotEmpty() }.joinToString(".") to build { field.set(it, value) }
            }
        } + unknown
    }

    private fun Type.item(): Class<*> {
        val item = (this as ParameterizedType).actualTypeArguments.single()
        return (item as? WildcardType)?.upperBounds?.single() as? Class<*> ?: item as Class<*>
    }

    private fun secretsOf(
        type: Class<*>,
        depth: Int,
    ): List<Pair<String, Any>> =
        when {
            type == String::class.java -> listOf("" to SECRET.utf8())
            type == ByteString::class.java -> listOf("" to SECRET)
            Message::class.java.isAssignableFrom(type) && depth < MAX_DEPTH -> secretIn(type.asMessage(), depth + 1)
            else -> emptyList()
        }

    @Suppress("UNCHECKED_CAST")
    private fun Class<*>.asMessage() = this as Class<Message<*, *>>

    private companion object {
        val SECRET = "a very secret text".encodeUtf8()

        const val NEW_FIELD = 9000

        /** Some messages contain themselves. */
        const val MAX_DEPTH = 5
    }
}
