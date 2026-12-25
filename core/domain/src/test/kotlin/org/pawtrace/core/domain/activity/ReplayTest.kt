package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ReplayTest {
    private val nala = SubjectId("nala")
    private val thresholds = FreshnessThresholds(live = 2.minutes, stale = 5.minutes, lost = 10.minutes)

    /** One position a minute, a hundred metres to the north each time. */
    private fun leg(minutes: IntRange) =
        minutes.map {
            val place = Geodesy.destination(Samples.PLACE, 0.0, 100.0 * it)
            RoutePoint(Samples.START + it.minutes, place, 100.0 * it, altitudeM = null, speedKmh = null)
        }

    private val way = ActivityRoute(listOf(leg(1..10), leg(20..30)))
    private val routes = OutingRoutes(mapOf(nala to way), way, thresholds = mapOf(nala to thresholds))
    private val replay = Replay(routes)

    private fun placeAt(moment: Duration) = replay.placesAt(Samples.START + moment)[nala]

    @Test
    fun `an animal is where it was heard for the last time, with the age of then`() {
        assertNull(placeAt(59.seconds))
        assertEquals(ReplayPlace(way.points[0], Duration.ZERO, Freshness.LIVE), placeAt(1.minutes))
        assertEquals(ReplayPlace(way.points[2], 59.seconds, Freshness.LIVE), placeAt(3.minutes + 59.seconds))
        assertEquals(ReplayPlace(way.points[3], Duration.ZERO, Freshness.LIVE), placeAt(4.minutes))
    }

    @Test
    fun `its position gets old while nobody hears it`() {
        val last = way.points[9]
        assertEquals(ReplayPlace(last, 2.minutes, Freshness.LIVE), placeAt(12.minutes))
        assertEquals(ReplayPlace(last, 5.minutes, Freshness.DELAYED), placeAt(15.minutes))
        assertEquals(ReplayPlace(last, 9.minutes, Freshness.STALE), placeAt(19.minutes))
        assertEquals(ReplayPlace(way.points.last(), 60.minutes, Freshness.STALE), placeAt(90.minutes))
    }

    @Test
    fun `the user is only on the known way`() {
        assertNull(replay.userAt(Samples.START))
        assertEquals(way.points[1].position, replay.userAt(Samples.START + 150.seconds))
        assertNull(replay.userAt(Samples.START + 15.minutes))
        assertEquals(way.points[10].position, replay.userAt(Samples.START + 20.minutes))
        assertNull(replay.userAt(Samples.START + 31.minutes))
    }

    @Test
    fun `a part of an outing only has what they did in it`() {
        val part = routes.during(Samples.START + 9.minutes..Samples.START + 21.minutes)
        assertEquals(listOf(leg(9..10), leg(20..21)), part.animals.getValue(nala).legs)
        assertEquals(part.animals.getValue(nala), part.user)
        assertEquals(emptyList(), routes.during(Samples.START + 12.minutes..Samples.START + 13.minutes).user.legs)
    }

    @Test
    fun `an animal without any position is not there`() =
        assertEquals(emptyMap(), Replay(OutingRoutes(mapOf(nala to ActivityRoute()))).placesAt(Samples.START))
}
