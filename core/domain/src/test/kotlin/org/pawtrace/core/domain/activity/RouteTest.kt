package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RouteTest {
    private val global = AppSettings.DEFAULT
    private val own = EffectiveSubjectSettings(Samples.subject("Nala").overrides, Samples.DOG, global)

    private fun routeOf(fixes: List<PositionFix>) = Route.of(fixes, own, global)

    /** [toEastM] metres from the start, after [time]. */
    private fun at(
        time: Duration,
        toEastM: Double,
    ): PositionFix {
        val moment = Samples.START + time
        val place = Geodesy.destination(Samples.PLACE, 90.0, toEastM)
        return Samples.fix(minute = 0).copy(position = place, fixTime = moment, rxTime = moment)
    }

    /** One position every minute. */
    private fun walk(vararg toEastM: Double) = toEastM.mapIndexed { index, m -> at(index.minutes, m) }

    private fun assertDistance(
        expectedM: Double,
        route: Route,
    ) = assertEquals(expectedM, route.distanceM, 0.5)

    @Test
    fun `the distance is that of the way, and not that from the start`() {
        val route = routeOf(walk(0.0, 100.0, 250.0, 100.0, 0.0))
        assertDistance(500.0, route)
        assertEquals(5, route.fixes)
        assertEquals(1.minutes, route.interval)
        assertEquals(4.minutes, route.followed)
    }

    @Test
    fun `the order in which the positions arrive does not matter`() {
        assertEquals(routeOf(walk(0.0, 100.0, 250.0)), routeOf(walk(0.0, 100.0, 250.0).reversed()))
    }

    @Test
    fun `an animal at rest does not walk, but one that goes slowly does`() {
        assertDistance(0.0, routeOf(walk(0.0, 4.0, 1.0, 6.0, 0.0, 5.0)))
        assertDistance(36.0, routeOf(walk(0.0, 6.0, 12.0, 18.0, 24.0, 30.0, 36.0)))
    }

    @Test
    fun `a jump that no dog can make is not true`() {
        val route = routeOf(walk(0.0, 100.0, 5_000.0, 300.0, 400.0))
        assertDistance(400.0, route)
        assertEquals(4, route.fixes)
    }

    @Test
    fun `a position with little accuracy does not count`() {
        val walk = walk(0.0, 100.0, 200.0)
        // 25 times the 5 metres of pos.uereM.
        assertDistance(200.0, routeOf(walk.map { it.copy(pdop = 2.0) }))
        assertEquals(2, routeOf(listOf(walk[0], walk[1].copy(pdop = 25.0), walk[2])).fixes)
        assertEquals(0, routeOf(walk.map { it.copy(precisionBits = 13) }).fixes)
    }

    @Test
    fun `nobody knows the way in a gap`() {
        val before = listOf(at(0.minutes, 0.0), at(1.minutes, 100.0))
        val after = listOf(at(30.minutes, 2_000.0), at(31.minutes, 2_100.0))
        val route = routeOf(before + after)
        assertDistance(200.0, route)
        assertEquals(2.minutes, route.followed)
    }

    @Test
    fun `the pace of the tracker says what a gap is`() {
        // With few positions, a slow tracker is not full of gaps.
        assertDistance(300.0, routeOf((0..3).map { at((it * 15).minutes, it * 100.0) }))
        // With enough of them, what is normal for others is a gap for this one: 45 s is longer than 3 × 10 s.
        val fast = (0..12).map { at((it * 10).seconds, it * 20.0) }
        val later = listOf(at(165.seconds, 400.0), at(175.seconds, 420.0))
        assertDistance(260.0, routeOf(fast + later))
    }

    @Test
    fun `without positions there is no way`() {
        assertEquals(Route(), routeOf(emptyList()))
        assertEquals(Route(fixes = 1), routeOf(walk(0.0)))
    }

    @Test
    fun `a way is cut where nobody knows it`() {
        val before = listOf(at(0.minutes, 0.0), at(1.minutes, 100.0))
        val after = listOf(at(30.minutes, 2_000.0), at(31.minutes, 2_100.0))
        val wrong = at(90.seconds, 90_000.0)
        assertEquals(listOf(before, after), Route.parts(after + wrong + before, own, global))
        assertEquals(emptyList(), Route.parts(emptyList(), own, global))
        assertEquals(listOf(before.take(1)), Route.parts(before.take(1), own, global))
    }
}
