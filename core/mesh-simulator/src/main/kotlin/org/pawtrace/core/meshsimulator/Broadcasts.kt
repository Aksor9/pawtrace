package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What each collar sends without being asked. */
internal class Broadcasts(
    private val agenda: Agenda,
    private val packets: Packets,
    private val instantOf: (Duration) -> Instant,
) {
    private class Series(
        var lastPosition: LatLonE7? = null,
        var lastAt: Duration = Duration.ZERO,
    )

    /** The positions of each collar. A change of the interval starts a new series. */
    private val current = mutableMapOf<NodeNum, Series>()

    fun start(collar: Collar) {
        // Trackers do not wait for each other: each one has its own phase.
        startPositions(collar, collar.positionInterval * collar.random.nextDouble())
        if (collar.spec.isNew) addIntroduction(collar, INTRODUCTION_DELAY)
        val telemetryInterval = collar.spec.telemetryIntervalSec.seconds
        addTelemetry(collar, telemetryInterval * collar.random.nextDouble(), telemetryInterval)
        collar.spec.events.forEach { event ->
            when (event) {
                is NodeEvent.PublicKeyChange -> addIntroduction(collar, event.atSec.seconds, collar::changeKey)
                is NodeEvent.FactoryReset -> addReset(collar, event.atSec.seconds)
                is NodeEvent.Reboot -> addIntroduction(collar, (event.atSec + event.durationSec).seconds)
                else -> Unit
            }
        }
    }

    /** Sends positions from [first] on, instead of the previous series. */
    fun startPositions(
        collar: Collar,
        first: Duration,
    ) {
        val series = Series()
        current[collar.num] = series
        addPosition(collar, first, series)
    }

    private fun addIntroduction(
        collar: Collar,
        at: Duration,
        change: () -> Unit = {},
    ) = agenda.add(at) {
        change()
        heard(collar, at) { listOf(MeshEvent.NodeUpdated(packets.node(collar).copy(lastHeardAt = instantOf(at)))) }
    }

    /** Nobody notices. */
    private fun addReset(
        collar: Collar,
        at: Duration,
    ) = agenda.add(at) {
        collar.reset()
        emptyList()
    }

    private fun addTelemetry(
        collar: Collar,
        at: Duration,
        interval: Duration,
    ) {
        agenda.add(at) {
            addTelemetry(collar, at + interval, interval)
            heard(collar, at) { listOf(MeshEvent.TelemetryReceived(packets.telemetry(collar, at))) }
        }
    }

    private fun addPosition(
        collar: Collar,
        at: Duration,
        series: Series,
    ) {
        agenda.add(at) {
            if (current[collar.num] !== series) return@add emptyList()
            val smart = collar.smartBroadcastAt(at)
            addPosition(collar, at + (smart?.minIntervalSec?.seconds ?: collar.positionInterval), series)
            val position = collar.positionAt(at)
            if (smart != null && !smart.isDue(position, at, series)) return@add emptyList()
            series.lastPosition = position
            series.lastAt = at
            heard(collar, at) {
                val fix = packets.position(collar, at)
                addCopies(collar, fix, at)
                listOf(MeshEvent.PositionReceived(fix))
            }
        }
    }

    private fun NodeEvent.SmartBroadcast.isDue(
        position: LatLonE7,
        at: Duration,
        series: Series,
    ): Boolean {
        val previous = series.lastPosition ?: return true
        return at - series.lastAt >= maxIntervalSec.seconds || Geodesy.distanceM(previous, position) >= minDistanceM
    }

    /** The other copies arrive later and through more nodes. */
    private fun addCopies(
        collar: Collar,
        fix: PositionFix,
        at: Duration,
    ) {
        for (hops in 1 until collar.copiesAt(at)) {
            val later = at + (hops * collar.random.nextDouble(MIN_COPY_DELAY_SEC, MAX_COPY_DELAY_SEC)).seconds
            val rxTime = instantOf(later)
            val copy =
                fix.copy(
                    // Without a time, that of the reception is all there is.
                    fixTime = if (fix.timeApproximate) rxTime else fix.fixTime,
                    rxTime = rxTime,
                    reception = fix.reception.copy(hopsAway = hops),
                )
            agenda.add(later) { listOf(Happening.Received(MeshEvent.PositionReceived(copy))) }
        }
    }

    private fun heard(
        collar: Collar,
        at: Duration,
        events: () -> List<MeshEvent>,
    ): List<Happening> = if (collar.isHeardAt(at)) events().map(Happening::Received) else emptyList()

    private companion object {
        val INTRODUCTION_DELAY = 5.seconds
        const val MIN_COPY_DELAY_SEC = 0.5
        const val MAX_COPY_DELAY_SEC = 3.0
    }
}
