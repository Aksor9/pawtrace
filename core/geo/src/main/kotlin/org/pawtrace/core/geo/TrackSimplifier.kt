package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.math.cos
import kotlin.math.hypot

/** Douglas–Peucker: drops the points that are closer than a tolerance to the simplified line. */
public object TrackSimplifier {
    /** Keeps the first and last points. Every dropped point is within [toleranceM] of the result. */
    public fun simplify(
        track: List<LatLonE7>,
        toleranceM: Double,
    ): List<LatLonE7> {
        require(toleranceM >= 0.0) { "Negative tolerance" }
        if (track.size < 3 || toleranceM == 0.0) return track
        val keep = BooleanArray(track.size)
        keep[0] = true
        keep[track.lastIndex] = true
        // A stack instead of recursion: a long straight track would overflow it.
        val pending = ArrayDeque(listOf(0 to track.lastIndex))
        while (pending.isNotEmpty()) {
            val (first, last) = pending.removeLast()

            fun errorAt(index: Int) = distanceToSegmentM(track[index], track[first], track[last])
            val farthest = (first + 1 until last).maxByOrNull(::errorAt)
            if (farthest != null && errorAt(farthest) > toleranceM) {
                keep[farthest] = true
                pending += first to farthest
                pending += farthest to last
            }
        }
        return track.filterIndexed { index, _ -> keep[index] }
    }

    /** Planar approximation around [point], exact enough at the scale of an outing. */
    private fun distanceToSegmentM(
        point: LatLonE7,
        a: LatLonE7,
        b: LatLonE7,
    ): Double {
        val metresPerDegree = Wgs84.MEAN_RADIUS.toRadians()
        val lonScale = metresPerDegree * cos(point.latitude.toRadians())
        val ax = normalizeLongitude(a.longitude - point.longitude) * lonScale
        val ay = (a.latitude - point.latitude) * metresPerDegree
        val dx = normalizeLongitude(b.longitude - a.longitude) * lonScale
        val dy = (b.latitude - a.latitude) * metresPerDegree
        val lengthSq = dx * dx + dy * dy
        val t = if (lengthSq == 0.0) 0.0 else (-(ax * dx + ay * dy) / lengthSq).coerceIn(0.0, 1.0)
        return hypot(ax + t * dx, ay + t * dy)
    }
}
