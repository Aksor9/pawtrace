package org.pawtrace.core.domain.search

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.domain.tracking.WatchedAnimal
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** One animal, as the user who goes after it needs to see it. */
public data class AnimalSight(
    public val status: SubjectStatus,
    public val user: UserWhereabouts,
    public val now: Instant,
    /** Where it has been lately, oldest first. */
    public val track: List<LatLonE7> = emptyList(),
    /** `null` if it wears no collar. */
    public val controls: CollarControls? = null,
    public val movement: Movement? = null,
    public val signal: CollarSignal? = null,
    /** The last time that its collar said anything, a position or not. */
    public val lastHeardAt: Instant? = null,
    /** Without the gateway, nothing of this can change. */
    public val isConnected: Boolean = false,
    /** Its collar would not keep a short interval, so there is no search mode for it (SDD §9.8). */
    public val isChannelPublic: Boolean = false,
    /** The user is at the last position of the animal, within the error of both GPS. */
    public val isThere: Boolean = false,
    public val advice: List<SearchAdvice> = emptyList(),
) {
    /** From the user to its last position. */
    public val distanceM: Double? get() = measure(Geodesy::distanceM)

    /** From the user, clockwise from the true north. */
    public val bearingDeg: Double? get() = measure(Geodesy::initialBearingDeg)

    /** How much higher than the user its last position is. The height of a GPS is not very good. */
    public val heightAboveUserM: Double?
        get() {
            val here = user.place?.location?.altitudeM
            val there = status.position?.fix?.altitudeM
            return if (here == null || there == null) null else there - here
        }

    private fun measure(how: (from: LatLonE7, to: LatLonE7) -> Double?): Double? {
        val here = user.place?.location?.position
        val there = status.position?.fix?.position
        return if (here == null || there == null) null else how(here, there)
    }
}

/** Joins what the app knows about an animal for the screens that are only about it (SDD §14.2). */
public class AnimalSearch(
    private val monitor: SubjectStatusMonitor,
    private val tracks: SubjectTracks,
    private val locator: UserLocator,
    private val collars: CollarControl,
    private val gateway: MeshGateway,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * `null` if the animal does not exist or is archived.
     *
     * @param use how good the position of the user has to be.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun sight(
        id: SubjectId,
        use: LocationUse,
    ): Flow<AnimalSight?> {
        val controls = collars.collarOf(id).flatMapLatest { if (it == null) flowOf(null) else collars.controls(it) }
        val animal = monitor.watched.map { all -> all.find { it.status.subject.id == id } }
        val hearing = combine(settings.settings, gateway.connectionState) { global, state -> global to state }
        return combine(
            animal,
            locator.whereabouts(use),
            tracks.of(id),
            controls,
            hearing,
        ) { animal, user, track, controls, (global, state) ->
            animal?.let {
                val info = (state as? ConnectionState.Ready)?.gateway
                AnimalSight(it.status, user, clock.now(), track, controls, isConnected = info != null)
                    .copy(isChannelPublic = info != null && (it.record.channelIndex ?: 0) in info.publicChannels)
                    .with(it, global)
            }
        }
    }

    private fun AnimalSight.with(
        animal: WatchedAnimal,
        global: AppSettings,
    ): AnimalSight {
        val record = animal.record
        val own = record.recent.filter { it.subjectId == record.subject.id }
        val errorM =
            listOfNotNull(status.position?.uncertainty?.assumedM(global), user.place?.location?.accuracyM).sum()
        val known =
            copy(
                movement = movementOf(own, animal.thresholds, record.own(global).maxSpeedKmh.value, global),
                signal = signalOf(record.recent, animal.thresholds, global),
                lastHeardAt = record.tracker?.lastHeardAt,
                isThere = distanceM?.let { it <= errorM } == true,
            )
        return known.copy(advice = known.adviceWith(animal.thresholds.live, global))
    }
}
