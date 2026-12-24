package org.pawtrace.core.mesh.protocol

import com.squareup.wire.ProtoAdapter
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetrics
import org.meshtastic.proto.EnvironmentMetrics
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Routing
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.User
import org.pawtrace.core.model.LatLonE7
import java.io.IOException

/** With the names that a new node gives itself. The number of the node says as much as they do. */
internal fun User.safe(): User {
    val end = id.takeLast(NAME_LENGTH)
    return User.ADAPTER
        .redact(this)
        .newBuilder()
        .apply {
            long_name = "Meshtastic $end"
            short_name = end
            macaddr = ByteString.EMPTY
            public_key = this@safe.public_key.blank()
        }.build()
}

/** Without a place it stays so, because the app has to notice it. */
internal fun Position.safe(): Position =
    Position.ADAPTER
        .redact(this)
        .newBuilder()
        .apply {
            if (!latitude_i.isZero() || !longitude_i.isZero()) {
                latitude_i = SOMEWHERE.latE7
                longitude_i = SOMEWHERE.lonE7
            }
        }.build()

private fun Int?.isZero() = this == null || this == 0

internal fun MeshPacket.safe() =
    newBuilder()
        .apply {
            clearUnknownFields()
            public_key = ByteString.EMPTY
            encrypted = this@safe.encrypted?.blank()
            decoded = this@safe.decoded?.safe()
        }.build()

private fun Data.safe() =
    Data.ADAPTER
        .redact(this)
        .newBuilder()
        .apply {
            xeddsa_signature = ByteString.EMPTY
            val content = this@safe.payload
            payload =
                when (this@safe.portnum) {
                    PortNum.POSITION_APP -> content.rewrite(Position.ADAPTER) { it.safe() }
                    PortNum.NODEINFO_APP -> content.rewrite(User.ADAPTER) { it.safe() }
                    PortNum.TELEMETRY_APP -> content.rewrite(Telemetry.ADAPTER) { it.safe() }
                    PortNum.ROUTING_APP -> content.rewrite(Routing.ADAPTER) { it.safe() }
                    else -> content.blank()
                }
        }.build()

private fun Routing.safe() = Routing.Builder().apply { error_reason = this@safe.error_reason }.build()

/** The other kinds can have free text. */
private fun Telemetry.safe() =
    Telemetry
        .Builder()
        .apply {
            time = this@safe.time
            device_metrics = this@safe.device_metrics?.let(DeviceMetrics.ADAPTER::redact)
            environment_metrics = this@safe.environment_metrics?.let(EnvironmentMetrics.ADAPTER::redact)
        }.build()

private fun <T> ByteString.rewrite(
    adapter: ProtoAdapter<T>,
    change: (T) -> T,
): ByteString =
    try {
        adapter.encodeByteString(change(adapter.decode(this)))
    } catch (_: IOException) {
        blank()
    }

/** As long as it was, to see that something was there. */
internal fun ByteString.blank(): ByteString = ByteArray(size).toByteString()

private const val NAME_LENGTH = 4

/** The place of every node in a capture. */
private val SOMEWHERE = LatLonE7(426_500_000, 5_100_000)
