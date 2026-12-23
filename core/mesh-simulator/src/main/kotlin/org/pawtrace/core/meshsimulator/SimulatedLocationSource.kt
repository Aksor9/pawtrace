package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.UserLocation
import kotlin.random.Random

/**
 * Where the user of a scenario is, instead of where the phone is (RF-SIM-03). It needs no permission.
 *
 * Create it together with the connection to the gateway, because the times of the scenario count from there.
 *
 * @param clock must move together with the delays of the collectors.
 */
public class SimulatedLocationSource(
    private val scenario: Scenario,
    private val clock: Clock,
) : LocationSource {
    private val start = clock.now()

    override val availability: Flow<LocationAvailability> = flowOf(LocationAvailability.AVAILABLE)

    override fun locations(pace: LocationPace): Flow<UserLocation> =
        flow {
            val whereabouts = whereabouts()
            var last: LatLonE7? = null
            while (true) {
                val location = whereabouts()
                if (last == null || Geodesy.distanceM(last, location.position) >= pace.minDistanceM) {
                    last = location.position
                    emit(location)
                }
                delay(pace.interval)
            }
        }

    /** The position at each moment. It comes from the same seed as the gateway, so they are always together. */
    public fun whereabouts(): () -> UserLocation {
        val track = scenario.user.trajectory.toTrack(toPoint(scenario.user.start), Random(scenario.seed))
        return {
            val now = clock.now()
            UserLocation(track.positionAt((now - start) * scenario.timeScale), now, ACCURACY_M)
        }
    }

    private companion object {
        /** Of a phone under an open sky. */
        const val ACCURACY_M = 5.0
    }
}
