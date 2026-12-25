package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private val outing = Outing(OutingId("1"), "Walk", Samples.START)

private fun point(
    second: Int,
    location: UserLocation = UserLocation(Samples.PLACE, Samples.START, accuracyM = 4.5, altitudeM = 1_200.5),
) = UserTrackPoint(outing.id, location.copy(time = Samples.START + second.seconds))

public val UserTrackRepositoryContract: PortContract<UserTrackStorage> =
    PortContract {
        case("the track of an outing comes in order") { storage ->
            storage.outings.start(outing).assertOk()
            assertEquals(emptyList(), storage.track.ofOuting(outing.id).first())
            val rough = UserLocation(LatLonE7(-1, -2), Samples.START)
            val points = listOf(point(0), point(20, rough), point(10))
            points.forEach { storage.track.add(it).assertOk() }
            assertEquals(points.map { it.location }.sortedBy { it.time }, storage.track.ofOuting(outing.id).first())
            assertEquals(points.map { it.location }, storage.track.arrivals(outing.id).first())
        }
        case("there is one point of each moment, and nobody asks for its speed") { storage ->
            storage.outings.start(outing).assertOk()
            val first = point(0)
            storage.track.add(first.copy(location = first.location.copy(speedMps = 1.5))).assertOk()
            storage.track.add(point(0, UserLocation(LatLonE7(1, 2), Samples.START))).assertOk()
            assertEquals(listOf(first.location), storage.track.ofOuting(outing.id).first())
        }
        case("a track belongs to an outing, and goes away with it") { storage ->
            storage.track.add(point(0)).assertNotFound()
            storage.outings.start(outing).assertOk()
            storage.outings.finish(outing.id, Samples.START + 1.hours).assertOk()
            val other = Outing(OutingId("2"), "Another", Samples.START + 2.hours)
            storage.outings.start(other).assertOk()
            storage.track.add(point(0)).assertOk()
            storage.track.add(point(0).copy(outingId = other.id)).assertOk()
            storage.outings.delete(outing.id).assertOk()
            assertEquals(emptyList(), storage.track.ofOuting(outing.id).first())
            assertEquals(
                1,
                storage.track
                    .ofOuting(other.id)
                    .first()
                    .size,
            )
        }
    }
