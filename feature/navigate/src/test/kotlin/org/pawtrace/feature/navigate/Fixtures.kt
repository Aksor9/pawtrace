package org.pawtrace.feature.navigate

import org.pawtrace.core.designsystem.testing.SearchSamples
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.CollarSignal
import org.pawtrace.core.domain.search.Movement
import org.pawtrace.core.domain.search.SearchAdvice
import org.pawtrace.core.domain.search.SignalTrend
import org.pawtrace.core.domain.tracking.Battery
import org.pawtrace.core.domain.tracking.LastPosition
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.Samples
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal val Now = Samples.START + 8.minutes

/** The user is [distanceM] from the animal, which is to the northeast. */
internal fun userAt(distanceM: Double) =
    UserWhereabouts(
        LocationAvailability.AVAILABLE,
        UserPlace(
            UserLocation(Geodesy.destination(Samples.PLACE, 220.0, distanceM), Now, altitudeM = 1_650.0),
            UserPlaceSource.PHONE,
            2.seconds,
        ),
    )

/** On the way to an animal that is heard well. */
internal val Heard =
    AnimalSight(
        SubjectStatus(
            Samples.subject("Luna"),
            Freshness.LIVE,
            LastPosition(Samples.fix(7).copy(altitudeM = 1_712), 12.seconds, PositionUncertainty.Known(12.0)),
            Battery(86, isLow = false),
        ),
        userAt(340.0),
        Now,
        controls = CollarControls(Samples.NODE, hasBuzzer = true),
        movement = Movement.Towards(directionDeg = 300.0, speedKmh = 4.2),
        signal = CollarSignal.Direct(Now - 12.seconds, rssi = -96, snr = 6.5f, level = 0.7f, SignalTrend.CLOSER),
        lastHeardAt = Now - 12.seconds,
        isConnected = true,
    )

/** Its collar has said nothing for a while. */
internal val Silent =
    Heard.copy(
        status =
            Heard.status.copy(
                freshness = Freshness.STALE,
                position = LastPosition(Samples.fix(0), 8.minutes, PositionUncertainty.Unknown()),
                battery = Battery(14, isLow = true),
            ),
        user = userAt(1_350.0),
        movement = Movement.Still,
        signal = CollarSignal.Repeated(Now - 8.minutes, hops = 1),
        lastHeardAt = Now - 8.minutes,
        advice = listOf(SearchAdvice.CLIMB, SearchAdvice.GO_TO_LAST_POSITION),
    )

/** Its collar has just become faster. */
internal val Searched =
    Heard.copy(
        status =
            Heard.status.copy(
                intervals = SearchSamples.search(IntervalStatus.CONFIRMED),
                searchLeft = SearchSamples.left,
            ),
    )
