package org.pawtrace.core.meshsimulator

import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/** Where something is as time goes by. Times must not go back. */
internal fun interface Track {
    fun positionAt(at: Duration): LatLonE7
}

internal fun Trajectory.toTrack(
    start: LatLonE7,
    random: Random,
): Track =
    when (this) {
        Trajectory.Static -> Track { start }
        is Trajectory.RandomWalk -> RandomWalkTrack(start, this, random)
        is Trajectory.Route -> RouteTrack(geometry.coordinates.map { toPoint(it.reversed()) }, speedMps)
    }

/** Moves in short straight steps, so that the path does not depend on when someone asks for it. */
private class RandomWalkTrack(
    private val center: LatLonE7,
    private val walk: Trajectory.RandomWalk,
    private val random: Random,
) : Track {
    private var position = center
    private var bearing = random.nextDouble(FULL_TURN)
    private var elapsed = Duration.ZERO

    override fun positionAt(at: Duration): LatLonE7 {
        while (elapsed + STEP <= at) {
            step()
            elapsed += STEP
        }
        return position
    }

    private fun step() {
        bearing += random.nextDouble(-MAX_TURN, MAX_TURN)
        val stepM = walk.speedMps * STEP.toDouble(DurationUnit.SECONDS)
        val next = Geodesy.destination(position, bearing, stepM)
        position =
            if (Geodesy.distanceM(center, next) <= walk.maxRadiusM) {
                next
            } else {
                // At the edge it turns back, without passing the centre if the step is long.
                bearing = Geodesy.initialBearingDeg(position, center) ?: bearing
                Geodesy.destination(position, bearing, stepM.coerceAtMost(Geodesy.distanceM(position, center)))
            }
    }

    private companion object {
        val STEP = 5.seconds
        const val FULL_TURN = 360.0
        const val MAX_TURN = 40.0
    }
}

/** Goes along a line and back, at a constant speed. */
private class RouteTrack(
    private val points: List<LatLonE7>,
    private val speedMps: Double,
) : Track {
    private val lengths = points.zipWithNext(Geodesy::distanceM)

    // Never zero, so that a line whose points are all equal is a place to stay.
    private val total = lengths.sum().coerceAtLeast(1.0)

    override fun positionAt(at: Duration): LatLonE7 {
        val travelled = (speedMps * at.toDouble(DurationUnit.SECONDS)).mod(2 * total)
        var remaining = if (travelled <= total) travelled else 2 * total - travelled
        var segment = 0
        while (segment < lengths.lastIndex && remaining > lengths[segment]) remaining -= lengths[segment++]
        val from = points[segment]
        val bearing = Geodesy.initialBearingDeg(from, points[segment + 1]) ?: return from
        return Geodesy.destination(from, bearing, remaining)
    }
}
