package org.pawtrace.core.domain.activity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.domain.outing.OutingBench
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class RouteBookTest {
    private fun check(test: suspend OutingBench.(TestScope) -> Unit) = runTest { OutingBench().setUp().test(this) }

    private suspend fun OutingBench.routesNow() = assertNotNull(routes.routes(outing.id).first())

    private suspend fun FakeClock.minutes(
        count: Int,
        during: suspend (minute: Int) -> Unit,
    ) = repeat(count) {
        during(it)
        advanceBy(1.minutes)
    }

    @Test
    fun `it tells where everybody went`() =
        check {
            outings.start(outing)
            clock.minutes(5) { minute ->
                hear(nala, toEastM = 50.0 * minute)
                walk(toEastM = 20.0 * minute)
            }
            val routes = routesNow()
            assertEquals(setOf(nala.id, luna.id), routes.animals.keys)
            assertEquals(ActivityRoute(), routes.animals[luna.id])
            assertEquals(
                200.0,
                routes.animals
                    .getValue(nala.id)
                    .points
                    .last()
                    .distanceM,
                0.1,
            )
            assertEquals(
                80.0,
                routes.user.points
                    .last()
                    .distanceM,
                0.1,
            )
            assertEquals(
                Samples.PLACE,
                routes.user.points
                    .first()
                    .position,
            )
            // It goes on, although nothing else changes.
            hear(nala, toEastM = 300.0)
            assertEquals(
                6,
                routesNow()
                    .animals
                    .getValue(nala.id)
                    .points.size,
            )
        }

    @Test
    fun `it is that of the outing as the user left it`() =
        check {
            outings.start(outing)
            clock.minutes(5) { minute ->
                hear(nala, toEastM = 50.0 * minute)
                hear(luna, toEastM = 30.0 * minute)
            }
            val cut = OutingCut(from = Samples.START + 2.minutes, subjects = setOf(luna.id))
            outings.edit(outing.copy(cut = cut))
            val routes = routesNow()
            assertEquals(setOf(nala.id), routes.animals.keys)
            assertEquals(
                100.0,
                routes.animals
                    .getValue(nala.id)
                    .points
                    .last()
                    .distanceM,
                0.1,
            )
        }

    @Test
    fun `an outing that does not exist has no routes`() = check { assertNull(routes.routes(OutingId("9")).first()) }
}
