package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.activity.ActivityRules
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import kotlin.time.Duration.Companion.seconds

/** Stores where the user goes during an outing, also with the screen off (RF-EST-04). */
public class UserTrackRecorder(
    private val outings: OutingRepository,
    private val track: UserTrackRepository,
    private val locator: UserLocator,
    private val settings: SettingsRepository,
    private val logger: Logger,
) {
    /** Until it is cancelled. The GPS of the phone only works during an outing. */
    public suspend fun run(): Unit =
        outings.active
            .map { it?.id }
            .distinctUntilChanged()
            .collectLatest { id -> if (id != null) follow(id) }

    private suspend fun follow(id: OutingId) {
        // The app can have died in the middle of the outing.
        var last = track.ofOuting(id).first().lastOrNull()
        combine(locator.whereabouts(LocationUse.BACKGROUND), settings.settings, ::Pair).collect { (now, global) ->
            val location = now.place?.location
            if (location != null && (last?.let { isNews(it, location, global) } != false)) {
                when (val result = track.add(UserTrackPoint(id, location))) {
                    is AppResult.Ok -> last = location
                    is AppResult.Err -> logger.log(LogLevel.WARN, TAG, "Could not store a point: ${result.error.code}")
                }
            }
        }
    }

    /** Someone who rests is also somewhere, and without any point of that time it would be a gap. */
    private fun isNews(
        last: UserLocation,
        next: UserLocation,
        global: AppSettings,
    ): Boolean {
        val time = next.time - last.time
        val hasMoved =
            Geodesy.distanceM(last.position, next.position) >= global[Defaults.STATS_USER_TRACK_MIN_DISTANCE_M]
        val another = global[Defaults.STATS_USER_TRACK_INTERVAL_SEC].seconds
        return time.isPositive() && (hasMoved || time + another >= ActivityRules.ofUser(global).longestStep(null))
    }

    private companion object {
        const val TAG = "track"
    }
}
