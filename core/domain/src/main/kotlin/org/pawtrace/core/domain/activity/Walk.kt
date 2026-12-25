package org.pawtrace.core.domain.activity

import org.pawtrace.core.geo.Geodesy
import kotlin.time.Duration

/**
 * Steps 4 to 9 of SDD §10.6: what somebody walked, one good position after the other.
 *
 * @param longest without a position for longer than this, nobody knows the way.
 * @param onStretch receives the way in pieces, each one after the other, except in the gaps.
 */
internal class Walk(
    val rules: ActivityRules,
    val longest: Duration,
    private val onStretch: (Stretch) -> Unit = {},
) {
    private val speed = SpeedMeter(rules.speedSmoothing)
    private val altitudes = Altitudes(rules)
    private var last: TrackPoint? = null

    /** From where the next step is measured. */
    private var start: TrackPoint? = null

    var fixes = 0
        private set
    var distanceM = 0.0
        private set

    /** Without the gaps. */
    var followed = Duration.ZERO
        private set
    var movingTime = Duration.ZERO
        private set

    /** What they walked in [movingTime]. */
    var movingM = 0.0
        private set
    var gaps = 0
        private set
    var gapTime = Duration.ZERO
        private set

    val maxSpeedKmh: Double? get() = speed.maxKmh

    val climb: Climb? get() = altitudes.climb

    fun add(point: TrackPoint) {
        last?.let { from ->
            val duration = point.time - from.time
            if (duration > longest) skip(duration) else step(from, point)
        }
        if (start == null) start = point
        last = point
        fixes++
        altitudes.add(point)
    }

    /** A gap adds nothing, although they are in another place after it. */
    private fun skip(duration: Duration) {
        gaps++
        gapTime += duration
        start = null
        speed.cut()
        altitudes.cut()
    }

    /**
     * A step shorter than `stats.stationaryJitterM` can be an error of the GPS, so the next one is measured from
     * the same place: who walks slowly also gets far.
     */
    private fun step(
        from: TrackPoint,
        to: TrackPoint,
    ) {
        val step = Stretch.between(from, to)
        followed += step.duration
        val origin = start ?: from
        val stretch = if (origin === from) step else Stretch.between(origin, to)
        if (stretch.distanceM < rules.jitterM) return
        distanceM += stretch.distanceM
        if (step.distanceM < rules.jitterM) {
            note(stretch)
        } else {
            // They were still until now.
            if (origin != from) note(Stretch(0.0, from.time - origin.time))
            note(step)
        }
        start = to
    }

    private fun note(stretch: Stretch) {
        speed.add(stretch)
        onStretch(stretch)
        if (stretch.speedKmh >= rules.movingSpeedKmh) {
            movingTime += stretch.duration
            movingM += stretch.distanceM
        }
    }
}

/** A piece of the way in a straight line. */
internal data class Stretch(
    val distanceM: Double,
    val duration: Duration,
) {
    val speedKmh: Double get() = Geodesy.speedKmh(distanceM, duration)

    companion object {
        fun between(
            from: TrackPoint,
            to: TrackPoint,
        ) = Stretch(Geodesy.distanceM(from.position, to.position), to.time - from.time)
    }
}
