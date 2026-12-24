package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.Position
import org.meshtastic.sdk.firmwareSecondsToInstant
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.LatLonE7
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.time.Instant

/** The protocol sends the DOP in hundredths. */
private const val DOP_UNITS = 100.0
private val PRECISION_BITS = 1..32

/** The rest of the numbers are optional, and the ones that a node does not send arrive as zero (REV-02). */
internal class MappedPosition(
    val position: LatLonE7,
    val fixTime: Instant?,
    val altitudeM: Int?,
    val pdop: Double?,
    val satellites: Int?,
    val precisionBits: Int?,
)

/** Whether it says a place. Without one, it is a request for the position of another node. */
internal val Position.hasPlace: Boolean
    get() = latitude_i != null && longitude_i != null

/** Null if the coordinates do not exist. */
internal fun Position.map(profile: ProtocolProfile): MappedPosition? =
    place(profile)?.let {
        MappedPosition(
            position = it,
            fixTime = fixTime(),
            altitudeM = altitude,
            pdop = pdop(),
            satellites = sats_in_view.takeIf { count -> count > 0 },
            precisionBits = precision_bits.takeIf(PRECISION_BITS::contains),
        )
    }

private fun Position.place(profile: ProtocolProfile): LatLonE7? {
    fun toE7(raw: Int?) = (raw ?: 0) * profile.degreesPerUnit * LatLonE7.UNITS_PER_DEGREE
    return LatLonE7.ofE7OrNull(toE7(latitude_i).roundToInt(), toE7(longitude_i).roundToInt())
}

/**
 * `timestamp` is the time of the GPS, and only arrives if the collar has that flag. `time` is that of the
 * clock of the node when it sent the packet, and a collar without a fix repeats its last position.
 */
private fun Position.fixTime(): Instant? = timestamp.firmwareSecondsToInstant() ?: time.firmwareSecondsToInstant()

private fun Position.pdop(): Double? {
    val hundredths = if (PDOP != 0) PDOP.toDouble() else hypot(HDOP.toDouble(), VDOP.toDouble())
    return (hundredths / DOP_UNITS).takeIf { it > 0 }
}
