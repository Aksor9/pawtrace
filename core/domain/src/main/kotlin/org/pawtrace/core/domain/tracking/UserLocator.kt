package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.BatterySaver
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.freshness.FreshnessCalculator
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.GatewayGpsUse
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.UserLocation
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A place of the user always goes with its age (P3) and with who measured it. */
public data class UserPlace(
    public val location: UserLocation,
    public val source: UserPlaceSource,
    public val age: Duration,
)

public enum class UserPlaceSource {
    PHONE,

    /** The GPS of the node that the user carries. */
    GATEWAY,
}

/** What is known now about where the user is. */
public data class UserWhereabouts(
    /** Whether the phone could say it. */
    public val availability: LocationAvailability,
    /** `null` if nobody knows it now. An old one would give wrong distances. */
    public val place: UserPlace? = null,
)

/**
 * Where the user is, for the map and the virtual leash. The gateway goes with the user, so its GPS
 * replaces that of the phone as `loc.useGatewayGps` says (RF-CON-11).
 */
public class UserLocator(
    private val phone: LocationSource,
    private val gateway: MeshGateway,
    private val positions: PositionRepository,
    private val saver: BatterySaver,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * It emits when someone moves and at every `fresh.tickSec`, because places get old. The GPS of the
     * phone works while someone collects, except when that of the gateway is enough.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun whereabouts(use: LocationUse): Flow<UserWhereabouts> {
        val node = nodeWitnesses()
        val needsPhone = node.map { !it.isEnough }.distinctUntilChanged()
        val sightings =
            combine(phone.availability, needsPhone, ::Pair).distinctUntilChanged().flatMapLatest { (state, isNeeded) ->
                val isOn = isNeeded && state == LocationAvailability.AVAILABLE
                if (isOn) phoneSightings(use) else flowOf(PhoneSighting(state))
            }
        return combine(sightings, node) { sighting, witness -> decide(sighting, witness) }
            .conflate()
            .distinctUntilChanged()
    }

    private fun decide(
        sighting: PhoneSighting,
        witness: NodeWitness,
    ): UserWhereabouts {
        val own = sighting.placeAt(clock.now(), witness.maxAge)
        val place = if (witness.isEnough) witness.place else own ?: witness.place
        return UserWhereabouts(sighting.availability, place)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun phoneSightings(use: LocationUse): Flow<PhoneSighting> =
        settings.settings
            .map { LocationPace.of(use, it) }
            .distinctUntilChanged()
            .flatMapLatest(phone::locations)
            .map { PhoneSighting(LocationAvailability.AVAILABLE, it, seenAt = clock.now()) }
            .onStart { emit(PhoneSighting(LocationAvailability.AVAILABLE)) }

    private fun nodeWitnesses(): Flow<NodeWitness> {
        val ticks = FreshnessTicker(clock, settings.settings).ticks
        return combine(nodeFixes(), saver.isOn, settings.settings, ticks) { fix, isSaving, current, _ ->
            val use = current[Defaults.LOC_USE_GATEWAY_GPS]
            val maxAge = current[Defaults.ALERT_USER_POSITION_MAX_AGE_SEC].seconds
            NodeWitness(
                place = fix?.takeIf { use != GatewayGpsUse.NEVER }?.toPlace(current)?.takeIf { it.age <= maxAge },
                isPreferred = use == GatewayGpsUse.ALWAYS || (use == GatewayGpsUse.AUTOMATIC && isSaving),
                maxAge = maxAge,
            )
        }
    }

    /** A cut of the connection does not make a recent position wrong, so it stays with the last gateway. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun nodeFixes(): Flow<PositionFix?> =
        gateway.connectionState
            .filterIsInstance<ConnectionState.Ready>()
            .map { it.gateway }
            .distinctUntilChanged()
            .flatMapLatest { if (it.hasGps) positions.latestOf(it.nodeNum) else flowOf(null) }
            .onStart { emit(null) }

    private fun PositionFix.toPlace(current: AppSettings): UserPlace {
        val radiusM = (PositionUncertainty.of(this, current) as? PositionUncertainty.Known)?.radiusM
        val location = UserLocation(position, fixTime, radiusM, altitudeM?.toDouble())
        return UserPlace(location, UserPlaceSource.GATEWAY, FreshnessCalculator.age(this, clock.now()))
    }

    private class NodeWitness(
        /** Only if it is recent. */
        val place: UserPlace?,
        val isPreferred: Boolean,
        val maxAge: Duration,
    ) {
        /** The GPS of the phone can rest. */
        val isEnough: Boolean get() = isPreferred && place != null
    }

    private class PhoneSighting(
        val availability: LocationAvailability,
        val location: UserLocation? = null,
        /** With the clock of the phone, which can disagree with that of the satellites. */
        val seenAt: Instant? = null,
    ) {
        /** In a gorge the GPS says nothing new, and after a while the user is no longer there. */
        fun placeAt(
            now: Instant,
            maxAge: Duration,
        ): UserPlace? {
            if (location == null || seenAt == null) return null
            val age = (now - seenAt).coerceAtLeast(Duration.ZERO)
            return UserPlace(location, UserPlaceSource.PHONE, age).takeIf { age <= maxAge }
        }
    }
}
