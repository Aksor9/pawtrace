package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.Telemetry
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * What the gateway hears from each collar, and what it remembers.
 *
 * @param instantOf turns the time of the simulation into an instant.
 */
internal class Packets(
    private val userTrack: Track,
    private val instantOf: (Duration) -> Instant,
) {
    /** The node database of the gateway: the last position of each node. */
    private val nodeDb = mutableMapOf<NodeNum, PositionFix>()

    fun node(collar: Collar) =
        Node(
            num = collar.num,
            longName = collar.configuration.name?.long,
            shortName = collar.configuration.name?.short,
            hwModel = collar.spec.hwModel,
            role = collar.configuration.role?.name ?: collar.spec.role,
            publicKey = collar.publicKey,
        )

    fun position(
        collar: Collar,
        at: Duration,
    ): PositionFix {
        val spec = collar.spec
        val flags = collar.configuration.positionFlags.orEmpty()
        val precisionBits = collar.precisionBits
        val random = collar.random
        val measured = collar.measuredPositionAt(at)
        val altitudeM = (spec.altitudeM + random.nextGaussian() * spec.gpsNoiseM).roundToInt()
        val pdop = random.nextDouble(MIN_DOP, MAX_DOP)
        val satellites = random.nextInt(MIN_SATELLITES, MAX_SATELLITES)
        val rxTime = instantOf(at)
        // Meshtastic sends whole seconds.
        val fixTime = collar.clockErrorAt(at)?.let { Instant.fromEpochSeconds((rxTime + it).epochSeconds) }
        return PositionFix(
            nodeNum = collar.num,
            position = truncate(measured, precisionBits),
            fixTime = fixTime ?: rxTime,
            rxTime = rxTime,
            source = PositionSource.SIMULATED,
            timeApproximate = fixTime == null,
            altitudeM = altitudeM.takeIf { PositionFlag.ALTITUDE in flags },
            pdop = pdop.takeIf { PositionFlag.DOP in flags },
            satellitesInView = satellites.takeIf { PositionFlag.SATINVIEW in flags },
            precisionBits = precisionBits,
            reception = reception(collar, at),
            channel = ChannelRef(spec.channelIndex),
            packetId = random.nextLong(1, MAX_PACKET_ID),
        ).also { nodeDb[collar.num] = it }
    }

    fun telemetry(
        collar: Collar,
        at: Duration,
    ): Telemetry {
        val batteryPct = collar.batteryPctAt(at)
        val voltage = EMPTY_VOLTAGE + (FULL_VOLTAGE - EMPTY_VOLTAGE) * batteryPct / FULL_PERCENT
        return Telemetry(collar.num, instantOf(at), batteryPct.roundToInt(), voltage.toFloat())
    }

    /** Makes the gateway remember the start of [collar], from [age] before the connection. */
    fun rememberStart(
        collar: Collar,
        age: Duration,
    ) {
        val connection = instantOf(Duration.ZERO)
        nodeDb[collar.num] =
            PositionFix(
                nodeNum = collar.num,
                position = truncate(collar.start, collar.precisionBits),
                fixTime = Instant.fromEpochSeconds((connection - age).epochSeconds),
                rxTime = connection,
                source = PositionSource.SIMULATED,
                precisionBits = collar.precisionBits,
                channel = ChannelRef(collar.spec.channelIndex),
            )
    }

    /** The database keeps neither the packet nor its reception. Without a time, a position is useless. */
    fun remembered(
        node: NodeNum,
        at: Duration,
    ): MeshEvent.PositionReceived? =
        nodeDb[node]?.takeUnless { it.timeApproximate }?.let { fix ->
            MeshEvent.PositionReceived(
                PositionFix(
                    nodeNum = node,
                    position = fix.position,
                    fixTime = fix.fixTime,
                    rxTime = instantOf(at),
                    source = PositionSource.NODEDB,
                    altitudeM = fix.altitudeM,
                    precisionBits = fix.precisionBits,
                    channel = fix.channel,
                ),
            )
        }

    /** Path loss with the distance: only an approximation, enough to see the signal change. */
    private fun reception(
        collar: Collar,
        at: Duration,
    ): Reception {
        val distanceM = Geodesy.distanceM(userTrack.positionAt(at), collar.positionAt(at)).coerceAtLeast(1.0)
        val rssi = RSSI_AT_ONE_METRE - DECIBELS_PER_DECADE * log10(distanceM) + collar.random.nextGaussian()
        val snr = (rssi - NOISE_FLOOR_DBM).coerceIn(MIN_SNR, MAX_SNR)
        return Reception(snr.toFloat(), rssi.roundToInt(), hopsAway = 0)
    }

    private companion object {
        const val MIN_DOP = 1.0
        const val MAX_DOP = 2.5
        const val MIN_SATELLITES = 6
        const val MAX_SATELLITES = 15
        const val MAX_PACKET_ID = 0xFFFF_FFFFL
        const val RSSI_AT_ONE_METRE = -20.0
        const val DECIBELS_PER_DECADE = 27.0
        const val NOISE_FLOOR_DBM = -120.0
        const val MIN_SNR = -20.0
        const val MAX_SNR = 12.0
        const val EMPTY_VOLTAGE = 3.3
        const val FULL_VOLTAGE = 4.2
        const val FULL_PERCENT = 100
    }
}

/** What the firmware does to a position before sending it in a channel with less precision. */
internal fun truncate(
    position: LatLonE7,
    precisionBits: Int,
): LatLonE7 {
    if (precisionBits == Int.SIZE_BITS) return position
    val cell = 1 shl (Int.SIZE_BITS - precisionBits)
    val center = { value: Int -> (value and -cell) + cell / 2 }
    return LatLonE7.ofE7OrNull(center(position.latE7), center(position.lonE7)) ?: position
}
