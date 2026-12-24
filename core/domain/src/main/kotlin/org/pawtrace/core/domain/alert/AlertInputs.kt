package org.pawtrace.core.domain.alert

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.tracking.AnimalRecord
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.Outing

/** Joins all that the rules look at. */
public class AlertInputs(
    private val animals: AnimalRecords,
    private val outings: OutingRepository,
    places: PlaceRepository,
    private val gateway: MeshGateway,
    private val locator: UserLocator,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    private val drawn =
        combine(places.geofences, places.markers) { geofences, markers ->
            AlertPlaces(geofences.associateBy { it.id }, markers.associate { it.id to it.position })
        }

    /** It emits when something changes and at every `fresh.tickSec`, because silence says something too. */
    public fun of(rules: Flow<List<AlertRule>>): Flow<AlertInput> =
        flow {
            val startedAt = clock.now()
            val plans = combine(rules, outings.active, drawn, ::Plan)
            val ticks = FreshnessTicker(clock, settings.settings).ticks
            val now = combine(settings.settings, ticks) { current, _ -> current }
            emitAll(
                combine(plans, animals.all, links(), user(plans), now) { plan, animals, link, user, current ->
                    AlertInput(
                        now = clock.now(),
                        rules = plan.rules,
                        animals = animals.map { it.watched(current) },
                        settings = current,
                        link = link,
                        watchingSince = plan.outing?.startedAt ?: startedAt,
                        user = user,
                        outing = plan.outing,
                        places = plan.places,
                    )
                }.conflate(),
            )
        }

    private fun AnimalRecord.watched(current: AppSettings) =
        WatchedAnimal(subject, own(current), pace(current), groups, recent, tracker?.batteryPct)

    private fun links(): Flow<GatewayLink> =
        gateway.connectionState
            .runningFold<ConnectionState, GatewayLink?>(null) { last, state -> state.link(last) }
            .drop(1)
            .map(::checkNotNull)
            .distinctUntilChanged()

    /** Each attempt to connect goes on with the same cut. */
    private fun ConnectionState.link(last: GatewayLink?): GatewayLink =
        when (this) {
            is ConnectionState.Ready -> {
                last as? GatewayLink.Listening ?: GatewayLink.Listening(clock.now())
            }

            ConnectionState.Idle, ConnectionState.Scanning, ConnectionState.Disconnecting -> {
                GatewayLink.Unwanted
            }

            is ConnectionState.Active, is ConnectionState.Failed -> {
                last as? GatewayLink.Down ?: GatewayLink.Down(clock.now())
            }
        }

    /** The GPS of the phone only works if some rule needs it. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun user(plans: Flow<Plan>): Flow<UserPlace?> =
        plans
            .map { it.needsUser }
            .distinctUntilChanged()
            .flatMapLatest { isNeeded ->
                if (isNeeded) locator.whereabouts(LocationUse.ALERTS).map { it.place } else flowOf(null)
            }.onStart { emit(null) }

    private class Plan(
        val rules: List<AlertRule>,
        val outing: Outing?,
        val places: AlertPlaces,
    ) {
        val needsUser: Boolean
            get() =
                rules.any {
                    it.common.enabled && (outing != null || !it.common.outingOnly) && it.measuresFromUser()
                }

        private fun AlertRule.measuresFromUser() =
            when (this) {
                is AlertRule.LeashDistance -> reference == LeashReference.User
                is AlertRule.Immobile -> true
                else -> false
            }
    }
}
