package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.testing.contract.Samples
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Ways that somebody could have walked, whose length is known. */
internal object Trails {
    val START = Samples.START
    val RULES = rulesWith(AppSettings.DEFAULT)

    fun rulesWith(global: AppSettings) =
        ActivityRules.ofAnimal(EffectiveSubjectSettings(Samples.subject("Nala").overrides, Samples.DOG, global), global)

    /** [eastM] and [northM] metres from the start, after [after]. */
    fun at(
        after: Duration,
        eastM: Double = 0.0,
        northM: Double = 0.0,
        altitudeM: Double? = null,
    ): TrackPoint {
        val bearingDeg = Math.toDegrees(atan2(eastM, northM))
        val place = Geodesy.destination(Samples.PLACE, bearingDeg, hypot(eastM, northM))
        return TrackPoint(START + after, place, altitudeM)
    }

    /** One point every [every], from the first moment to the end of [during]. */
    fun walk(
        during: Duration = 1.hours,
        every: Duration = 15.seconds,
        point: (Duration) -> TrackPoint,
    ): List<TrackPoint> = (0..(during / every).toInt()).map { point(every * it) }

    fun statsOf(
        points: List<TrackPoint>,
        user: List<TrackPoint>? = null,
        during: Duration = 1.hours,
        rules: ActivityRules = RULES,
    ) = ActivityStats.of(points, user?.let(::pathOf), rules, START..START + during)

    fun pathOf(points: List<TrackPoint>) =
        UserPath(ActivityRules.ofUser(AppSettings.DEFAULT)).apply { points.forEach(::add) }

    /** An animal that comes and goes, stops, climbs and loses packets, with a tracker that is wrong at times. */
    fun random(random: Random): List<TrackPoint> {
        var time = Duration.ZERO
        var east = 0.0
        var north = 0.0
        var altitude = 1_500.0
        val unknownGround = listOf(0, 1, 5).random(random)
        return List(random.nextInt(2, 60)) {
            time += PACES.random(random)
            val reach = REACHES.random(random)
            east += random.nextDouble(-reach, reach + 1)
            north += random.nextDouble(-reach, reach + 1)
            altitude += random.nextDouble(-9.0, 10.0)
            val known = altitude.takeIf { random.nextInt(8) > 0 }
            val point = at(time, east + if (random.nextInt(15) == 0) 5_000.0 else 0.0, north, known)
            point.copy(
                uncertaintyM = if (random.nextInt(12) == 0) 90.0 else 8.0,
                groundM = (altitude - 40).takeIf { unknownGround == 0 || random.nextInt(unknownGround) > 0 },
            )
        }
    }

    private val PACES = listOf(0, 10, 15, 15, 15, 30, 60, 60, 170, 190, 900).map { it.seconds }
    private val REACHES = listOf(2.0, 8.0, 40.0, 90.0)
}
