package org.pawtrace.core.meshsimulator

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFlag

/**
 * What happens in a simulated mesh (SDD §16.2). It is read from JSON, and with the same [seed] it always
 * happens in the same way. Times count from the connection.
 */
@Serializable
public data class Scenario(
    public val id: String,
    public val seed: Long,
    /** Simulated seconds per real second. */
    public val timeScale: Double = 1.0,
    public val gateway: SimulatedGateway,
    public val user: SimulatedUser,
    public val nodes: List<SimulatedNode>,
    public val commandResponses: CommandResponses = CommandResponses(),
)

/** The nodes that the user already has, with their numbers and the names that they have in the mesh. */
public val Scenario.collars: Map<NodeNum, String>
    get() = nodes.filterNot { it.isNew }.flatMap { it.each() }.toMap()

internal fun SimulatedNode.each(): List<Pair<NodeNum, String>> =
    List(count) { NodeNum(nodeNum + it) to if (count == 1) longName else "$longName ${it + 1}" }

/** The node of the user. It is where the user is. */
@Serializable
public data class SimulatedGateway(
    public val nodeNum: Long,
    public val longName: String,
    public val firmware: String,
    public val hwModel: String? = null,
    public val region: String = "EU_868",
    /** Times when the phone loses the gateway. */
    public val disconnections: List<TimeWindow> = emptyList(),
    /** Without it, the node says nothing about its state. */
    public val battery: SimulatedBattery? = null,
    /** How busy the radio channel is, all the time. */
    public val channelUtilizationPct: Double = 0.0,
    public val telemetryIntervalSec: Int = DEFAULT_GATEWAY_TELEMETRY_INTERVAL_SEC,
    /** How often the node says where it is. Without it, it has no GPS. */
    public val positionIntervalSec: Int? = null,
    /** Indexes of its channels that everyone can read. */
    public val publicChannels: Set<Int> = emptySet(),
    /** How the mesh talks. It only changes the estimates: no simulated packet waits for another one. */
    public val radio: SimulatedRadio = SimulatedRadio(),
)

/** By default, the settings of the preset `LONG_FAST` and the limit of Europe. */
@Serializable
public data class SimulatedRadio(
    public val bandwidthKhz: Double = 250.0,
    public val spreadingFactor: Int = 11,
    public val codingRate: Int = 5,
    public val dutyCycle: Double? = 0.1,
)

@Serializable
public data class TimeWindow(
    public val atSec: Int,
    public val durationSec: Int,
)

@Serializable
public data class SimulatedUser(
    /** Latitude and longitude, in degrees. */
    public val start: List<Double>,
    public val trajectory: Trajectory = Trajectory.Static,
)

@Serializable
public data class SimulatedNode(
    public val nodeNum: Long,
    public val longName: String,
    /** How many nodes to make from this description. They get consecutive numbers. */
    public val count: Int = 1,
    /** Just out of the box: nobody hears it until the user sets it up. */
    public val isNew: Boolean = false,
    public val role: String = "TRACKER",
    public val hwModel: String = "TRACKER_T1000_E",
    /** Latitude and longitude, in degrees. By default, where the user starts. */
    public val start: List<Double>? = null,
    /** Each node starts at random up to this far from [start]. */
    public val startSpreadM: Double = 0.0,
    public val altitudeM: Int = DEFAULT_ALTITUDE_M,
    public val trajectory: Trajectory = Trajectory.Static,
    public val positionIntervalSec: Int = DEFAULT_POSITION_INTERVAL_SEC,
    /** How often it reads its GPS. Nothing depends on it, but an order can change it. */
    public val gpsIntervalSec: Int = DEFAULT_GPS_INTERVAL_SEC,
    public val telemetryIntervalSec: Int = DEFAULT_TELEMETRY_INTERVAL_SEC,
    /** Optional fields of its positions. A factory tracker sends none (REV-02). */
    public val positionFlags: Set<PositionFlag> =
        setOf(PositionFlag.ALTITUDE, PositionFlag.DOP, PositionFlag.SATINVIEW),
    public val precisionBits: Int = FULL_PRECISION_BITS,
    /** Typical error of its GPS. */
    public val gpsNoiseM: Double = DEFAULT_GPS_NOISE_M,
    public val channelIndex: Int = 0,
    public val battery: SimulatedBattery = SimulatedBattery(),
    /** How old is the position that the gateway remembers from before the connection, if any (REV-04). */
    public val nodeDbPositionAgeSec: Int? = null,
    public val events: List<NodeEvent> = emptyList(),
)

private const val DEFAULT_ALTITUDE_M = 1_500
private const val DEFAULT_POSITION_INTERVAL_SEC = 60
private const val DEFAULT_GPS_INTERVAL_SEC = 30
private const val DEFAULT_TELEMETRY_INTERVAL_SEC = 900

/** The firmware tells its own state to the phone much more often than to the mesh. */
private const val DEFAULT_GATEWAY_TELEMETRY_INTERVAL_SEC = 60
private const val DEFAULT_GPS_NOISE_M = 3.0
private const val FULL_PRECISION_BITS = 32
private const val DEFAULT_MAX_DELAY_SEC = 5.0

/** The node goes silent when it reaches zero. */
@Serializable
public data class SimulatedBattery(
    public val startPct: Double = 100.0,
    public val drainPctPerHour: Double = 0.0,
)

@Serializable
public sealed interface Trajectory {
    @Serializable
    @SerialName("static")
    public data object Static : Trajectory

    /** Wanders without going farther than [maxRadiusM] from the start. */
    @Serializable
    @SerialName("random_walk")
    public data class RandomWalk(
        public val maxRadiusM: Double,
        public val speedMps: Double,
    ) : Trajectory

    /** Follows a line, and turns around at the end. */
    @Serializable
    @SerialName("geojson_route")
    public data class Route(
        public val geometry: LineString,
        public val speedMps: Double,
    ) : Trajectory
}

/** A GeoJSON line: longitude goes before latitude. */
@Serializable
public data class LineString(
    public val type: String = LINE_STRING,
    public val coordinates: List<List<Double>>,
)

internal const val LINE_STRING = "LineString"

/** Something that happens to a node [atSec] seconds after the connection. */
@Serializable
public sealed interface NodeEvent {
    public val atSec: Int

    /** Nothing arrives from the node. */
    @Serializable
    @SerialName("signal_loss")
    public data class SignalLoss(
        override val atSec: Int,
        public val durationSec: Int,
    ) : NodeEvent

    /** The node is off for a while and introduces itself when it comes back. */
    @Serializable
    @SerialName("node_reboot")
    public data class Reboot(
        override val atSec: Int,
        public val durationSec: Int,
    ) : NodeEvent

    /** Somebody else uses the same number, or the node lost its configuration. */
    @Serializable
    @SerialName("public_key_change")
    public data class PublicKeyChange(
        override val atSec: Int,
    ) : NodeEvent

    /**
     * Somebody holds its buttons and it is as when it left the factory. The gateway does not hear it any more, and
     * the phone finds it to set it up again.
     */
    @Serializable
    @SerialName("factory_reset")
    public data class FactoryReset(
        override val atSec: Int,
    ) : NodeEvent

    /** Each packet arrives several times, through several nodes. */
    @Serializable
    @SerialName("duplicate_paths")
    public data class DuplicatePaths(
        override val atSec: Int,
        public val durationSec: Int,
        public val copies: Int,
    ) : NodeEvent

    /** The clock of the node is wrong by [offsetSec], or the node does not know the time if it is `null`. */
    @Serializable
    @SerialName("bad_time")
    public data class BadTime(
        override val atSec: Int,
        public val durationSec: Int,
        public val offsetSec: Long? = null,
    ) : NodeEvent

    /** The collar falls off: from here on it does not move, but its GPS still has noise. */
    @Serializable
    @SerialName("collar_dropped")
    public data class CollarDropped(
        override val atSec: Int,
    ) : NodeEvent

    /** The node sends when it moves enough, as trackers do from the factory (SDD §9.8). */
    @Serializable
    @SerialName("smart_broadcast")
    public data class SmartBroadcast(
        override val atSec: Int,
        public val minDistanceM: Double,
        public val minIntervalSec: Int,
        /** At rest it sends with this interval. */
        public val maxIntervalSec: Int,
    ) : NodeEvent
}

/** How the mesh answers to commands. */
@Serializable
public data class CommandResponses(
    public val requestPosition: ResponseModel = ResponseModel(),
    public val sendText: ResponseModel = ResponseModel(),
    public val writeConfig: ResponseModel = ResponseModel(),
)

@Serializable
public data class ResponseModel(
    public val probability: Double = 1.0,
    /** Shortest and longest time to answer. */
    public val delaySec: List<Double> = listOf(1.0, DEFAULT_MAX_DELAY_SEC),
)
