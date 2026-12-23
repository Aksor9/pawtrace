package org.pawtrace.feature.map

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.UserLocation
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The user, and what the phone knows about their location. */
internal data class Person(
    val availability: LocationAvailability,
    val location: UserLocation? = null,
    /** With the clock of the phone, which can disagree with that of the satellites. */
    val seenAt: Instant? = null,
) {
    /** In a gorge the GPS says nothing new, and after a while the user is no longer there. */
    fun locationAt(
        now: Instant,
        settings: AppSettings,
    ): UserLocation? {
        val maxAge = settings[Defaults.ALERT_USER_POSITION_MAX_AGE_SEC].seconds
        return location.takeIf { seenAt != null && now - seenAt <= maxAge }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun LocationSource.people(
    settings: Flow<AppSettings>,
    clock: Clock,
): Flow<Person> {
    val located =
        settings
            .map { LocationPace.of(LocationUse.MAP, it) }
            .distinctUntilChanged()
            .flatMapLatest(::locations)
            .map { Person(LocationAvailability.AVAILABLE, it, seenAt = clock.now()) }
            .onStart { emit(Person(LocationAvailability.AVAILABLE)) }
    return availability.distinctUntilChanged().flatMapLatest {
        if (it == LocationAvailability.AVAILABLE) located else flowOf(Person(it))
    }
}
