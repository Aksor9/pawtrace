package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.domain.settings.ElevationSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The settings `stats.*` for somebody, which decide what counts in their activity (SDD §10.6). */
public class ActivityRules private constructor(
    private val maxSpeedKmh: Int,
    /** How often a position is expected. */
    private val expectedInterval: Duration,
    private val settings: AppSettings,
) {
    internal val jitterM: Int = settings[Defaults.STATS_STATIONARY_JITTER_M]
    internal val movingSpeedKmh: Double = settings[Defaults.STATS_MOVING_SPEED_KMH]
    internal val speedSmoothing: Int = settings[Defaults.STATS_SPEED_SMOOTHING_FIXES]
    internal val elevationSmoothing: Int = settings[Defaults.STATS_ELEVATION_SMOOTHING_FIXES]
    internal val elevationHysteresisM: Int = settings[Defaults.STATS_ELEVATION_HYSTERESIS_M]

    internal val elevationSource: ElevationSource = settings[Defaults.STATS_ELEVATION_SOURCE]

    internal fun filter() = FixFilter(maxSpeedKmh, settings)

    /**
     * Without a position for longer than this, nobody knows the way.
     *
     * @param median the usual time between the positions that arrived. A slow tracker is not full of gaps, and
     * one that was fast for a while, because somebody was looking for the animal, is not full of them later.
     */
    internal fun longestStep(median: Duration?): Duration =
        maxOf(median ?: expectedInterval, expectedInterval) * settings[Defaults.STATS_GAP_FACTOR]

    /** How good some metrics are, with one position every [interval]. */
    internal fun qualityOf(
        interval: Duration?,
        coveragePct: Int,
    ): QualityLevel =
        when {
            interval == null ||
                interval > settings[Defaults.STATS_QUALITY_POOR_INTERVAL_SEC].seconds ||
                coveragePct < settings[Defaults.STATS_QUALITY_POOR_COVERAGE_PCT] -> QualityLevel.LOW

            interval <= settings[Defaults.STATS_QUALITY_GOOD_INTERVAL_SEC].seconds &&
                coveragePct >= settings[Defaults.STATS_QUALITY_GOOD_COVERAGE_PCT] -> QualityLevel.HIGH

            else -> QualityLevel.MEDIUM
        }

    public companion object {
        public fun ofAnimal(
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): ActivityRules = ActivityRules(own.maxSpeedKmh.value, own.expectedIntervalSec.value.seconds, global)

        /** For the track of the phone, which records it at its own pace. */
        public fun ofUser(global: AppSettings): ActivityRules =
            ActivityRules(
                global[Defaults.STATS_MAX_SPEED_KMH],
                global[Defaults.STATS_USER_TRACK_INTERVAL_SEC].seconds,
                global,
            )
    }
}
