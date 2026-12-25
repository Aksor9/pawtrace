package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/** One simulated node: what it does and what happens to it, without any knowledge of the mesh. */
internal class Collar(
    val num: NodeNum,
    val spec: SimulatedNode,
    private val nodes: SimulatedNodes,
    userStart: LatLonE7,
    seed: Long,
) {
    /** Random numbers of its radio and its GPS. The path has its own, so that it is always the same. */
    val random = Random(seed xor num.value)

    val configuration: NodeConfiguration get() = nodes.configurationOf(num)

    private val ownIntervals =
        TrackerIntervals(
            configuration.positionBroadcastSec.orDefault(FactoryConfiguration.positionBroadcastSec),
            configuration.gpsUpdateSec.orDefault(FactoryConfiguration.gpsUpdateSec),
        )

    /** How often it works. A command can change it. */
    var intervals: TrackerIntervals = ownIntervals

    val positionInterval: Duration get() = intervals.positionSec.seconds

    var publicKey: PublicKey = firstKeyOf(random)
        private set

    val start: LatLonE7 =
        Geodesy.destination(
            from = spec.start?.let(::toPoint) ?: userStart,
            bearingDeg = random.nextDouble(FULL_TURN),
            distanceM = spec.startSpreadM * random.nextDouble(),
        )
    private val track = spec.trajectory.toTrack(start, Random(seed xor num.value.inv()))
    private val droppedAt =
        spec.events
            .filterIsInstance<NodeEvent.CollarDropped>()
            .minOfOrNull { it.atSec.seconds }
            ?: Duration.INFINITE

    /** Where it really is. */
    fun positionAt(at: Duration): LatLonE7 = track.positionAt(minOf(at, droppedAt))

    /** Where its GPS says that it is. */
    fun measuredPositionAt(at: Duration): LatLonE7 =
        Geodesy.destination(positionAt(at), random.nextDouble(FULL_TURN), abs(random.nextGaussian()) * spec.gpsNoiseM)

    fun batteryPctAt(at: Duration): Double = spec.battery.pctAt(at)

    /** Whether a packet sent now arrives. */
    fun isHeardAt(at: Duration): Boolean =
        nodes.isInTheMesh(num) &&
            batteryPctAt(at) > 0.0 &&
            active<NodeEvent.SignalLoss>(at) { it.durationSec } == null &&
            active<NodeEvent.Reboot>(at) { it.durationSec } == null

    fun copiesAt(at: Duration): Int = active<NodeEvent.DuplicatePaths>(at) { it.durationSec }?.copies ?: 1

    /** How wrong its clock is, or `null` if it does not know the time. */
    fun clockErrorAt(at: Duration): Duration? {
        val event = active<NodeEvent.BadTime>(at) { it.durationSec } ?: return Duration.ZERO
        return event.offsetSec?.seconds
    }

    val hasSmartBroadcast: Boolean
        get() = configuration.smartBroadcast == true && spec.events.any { it is NodeEvent.SmartBroadcast }

    /** Of the positions in its main channel. */
    val precisionBits: Int get() = configuration.mainChannel?.positionPrecisionBits ?: spec.precisionBits

    val obeys: Boolean get() = nodes.obeys(num)

    val administrators: Set<PublicKey> get() = configuration.administrators.orEmpty()

    /** From now on, to those that have one of these [keys]. */
    fun obey(keys: Set<PublicKey>): Unit = nodes.change(num, NodeConfiguration(administrators = keys))

    var bluetooth: BluetoothAccess
        get() = checkNotNull(configuration.bluetooth) { "Every node says it" }
        set(value) = nodes.change(num, NodeConfiguration(bluetooth = value))

    /** It only matters with the intervals of the factory. With faster ones there is nothing to add. */
    fun smartBroadcastAt(at: Duration): NodeEvent.SmartBroadcast? =
        if (intervals != ownIntervals || !hasSmartBroadcast) {
            null
        } else {
            spec.events.filterIsInstance<NodeEvent.SmartBroadcast>().lastOrNull { it.atSec.seconds <= at }
        }

    /** Its key stays, as when only the configuration of a real node is reset. */
    fun reset(): Unit = nodes.reset(num)

    fun changeKey() {
        publicKey = firstKeyOf(random)
    }

    private inline fun <reified E : NodeEvent> active(
        at: Duration,
        durationSec: (E) -> Int,
    ): E? =
        spec.events.filterIsInstance<E>().find { at >= it.atSec.seconds && at < (it.atSec + durationSec(it)).seconds }

    private companion object {
        const val FULL_TURN = 360.0
    }
}

/** 0 is the default of the firmware. */
private fun Int?.orDefault(default: Int?): Int = takeIf { it != 0 } ?: default ?: 0

internal fun SimulatedBattery.pctAt(at: Duration): Double =
    (startPct - drainPctPerHour * at.toDouble(DurationUnit.HOURS)).coerceAtLeast(0.0)

/** Box-Muller: a normal distribution with mean 0 and deviation 1. */
internal fun Random.nextGaussian(): Double = sqrt(2 * -ln(1 - nextDouble())) * cos(2 * PI * nextDouble())
