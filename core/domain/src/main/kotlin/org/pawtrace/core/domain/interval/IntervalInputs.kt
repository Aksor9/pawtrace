package org.pawtrace.core.domain.interval

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.AnimalRecord
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.PositionSource
import kotlin.time.Instant

/** Joins what decides how often each collar has to work. */
public class IntervalInputs(
    animals: AnimalRecords,
    private val nodes: NodeRepository,
    outings: OutingRepository,
    settings: SettingsRepository,
) {
    internal val scenes: Flow<IntervalScene> =
        combine(animals.all, nodes.nodes, outings.active, settings.settings) { all, known, outing, current ->
            val heard = known.mapNotNull { node -> node.lastHeardAt?.let { node.num to it } }.toMap()
            IntervalScene(all.filter { it.tracker != null }.associateBy { it.tracker?.num }, heard, outing, current)
        }

    /** How the [collar] works by itself, according to its owner. */
    internal suspend fun agreedFor(collar: NodeNum): TrackerIntervals? =
        nodes.collars
            .first()
            .find { it.node == collar }
            ?.intervals
}

internal class IntervalScene(
    private val animals: Map<NodeNum?, AnimalRecord>,
    private val heardAt: Map<NodeNum, Instant>,
    private val outing: Outing?,
    val settings: AppSettings,
) {
    /** The ones that have to be faster now, although nobody has asked them yet. */
    val onOuting: Set<NodeNum> =
        animals
            .filterValues { it.isOnOuting() }
            .keys
            .filterNotNull()
            .toSet()

    fun animalWith(collar: NodeNum): AnimalRecord? = animals[collar]

    fun lastHeardAt(collar: NodeNum): Instant? = heardAt[collar]

    /** The one that its positions use. Until there is one, it is the main one of the gateway. */
    fun channelOf(collar: NodeNum): Int = animals[collar]?.channelIndex ?: 0

    fun goalOf(
        collar: NodeNum,
        state: IntervalState?,
        now: Instant,
    ): IntervalGoal {
        val searchUntil = state?.expiresAt?.takeIf { state.searchLeft(now) != null }
        return when {
            searchUntil != null -> IntervalGoal(IntervalProfile.SEARCH, state.requested, searchUntil)
            collar in onOuting -> IntervalGoal(IntervalProfile.OUTING, settings.outingIntervals)
            else -> IntervalGoal(IntervalProfile.NORMAL)
        }
    }

    private fun AnimalRecord.isOnOuting() =
        outing != null && subject.id in outing.subjects && own(settings).outingModeEnabled.value
}

internal val AppSettings.outingIntervals: TrackerIntervals
    get() =
        TrackerIntervals(
            get(Defaults.CMD_OUTING_MODE_INTERVAL_SEC),
            get(Defaults.CMD_OUTING_MODE_GPS_UPDATE_INTERVAL_SEC),
        )

internal val AppSettings.searchIntervals: TrackerIntervals
    get() =
        TrackerIntervals(
            get(Defaults.CMD_SEARCH_MODE_INTERVAL_SEC),
            get(Defaults.CMD_SEARCH_MODE_GPS_UPDATE_INTERVAL_SEC),
        )
