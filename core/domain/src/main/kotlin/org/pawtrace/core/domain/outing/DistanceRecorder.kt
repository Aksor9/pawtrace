package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.activity.FixFilter
import org.pawtrace.core.domain.activity.toTrackPoint
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.AnimalRecord
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.seconds

/**
 * Writes down how far each animal gets from the user during an outing (RF-SAL-03). It has to be done then,
 * because the way of the user is not stored until S12-T02.
 */
public class DistanceRecorder(
    private val animals: AnimalRecords,
    private val outings: OutingRepository,
    private val locator: UserLocator,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /** Until it is cancelled. The GPS of the phone only works during an outing. */
    public suspend fun run(): Unit =
        outings.active.distinctUntilChanged { old, new -> old?.id == new?.id }.collectLatest { outing ->
            if (outing != null) follow(outing, settings.settings.first())
        }

    private suspend fun follow(
        outing: Outing,
        global: AppSettings,
    ) {
        val filters = mutableMapOf<SubjectId, FixFilter>()
        val measured = mutableMapOf<SubjectId, PositionFix>()
        combine(animals.all, locator.whereabouts(LocationUse.BACKGROUND), ::Pair).collect { (animals, whereabouts) ->
            val place = whereabouts.place ?: return@collect
            animals.forEach { animal ->
                val fix = animal.latest?.takeIf { it.outingId == outing.id && it != measured[animal.subject.id] }
                if (fix != null && place.isFrom(fix, global)) {
                    measured[animal.subject.id] = fix
                    val filter = filters.getOrPut(animal.subject.id) { animal.filter(global) }
                    if (filter.accepts(fix.toTrackPoint(global))) {
                        val distanceM = Geodesy.distanceM(place.location.position, fix.position)
                        outings.noteDistance(outing.id, animal.subject.id, distanceM)
                    }
                }
            }
        }
    }

    private fun AnimalRecord.filter(global: AppSettings) = FixFilter(own(global).maxSpeedKmh.value, global)

    /** Whether the user was there when the animal was at [fix]. */
    private fun UserPlace.isFrom(
        fix: PositionFix,
        global: AppSettings,
    ): Boolean {
        val seenAt = clock.now() - age
        return (seenAt - fix.fixTime).absoluteValue <= global[Defaults.ALERT_USER_POSITION_MAX_AGE_SEC].seconds
    }
}
