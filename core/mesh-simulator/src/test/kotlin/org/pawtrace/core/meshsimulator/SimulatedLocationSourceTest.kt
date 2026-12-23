package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedLocationSourceTest {
    private fun TestScope.source(change: (Scenario) -> Scenario = { it }) =
        SimulatedLocationSource(
            change(assertIs<AppResult.Ok<Scenario>>(ScenarioReader().find("demo")).value),
            Clock { Samples.START + currentTime.milliseconds },
        )

    /** Metres between each location and the next one. */
    private fun List<UserLocation>.steps() = zipWithNext { a, b -> Geodesy.distanceM(a.position, b.position) }

    @Test
    fun `the user walks at the pace of the scenario`() =
        runTest {
            val source = source()
            assertEquals(LocationAvailability.AVAILABLE, source.availability.first())
            val seen = source.locations(LocationPace(5.seconds)).take(5).toList()
            assertEquals(List(4) { 5.seconds }, seen.zipWithNext { a, b -> b.time - a.time })
            assertTrue(seen.steps().all { it in 4.9..5.1 })
        }

    @Test
    fun `everyone who looks sees the user in the same place`() =
        runTest {
            val source = source { it.copy(user = it.user.copy(trajectory = Trajectory.RandomWalk(200.0, 1.0))) }
            val whereabouts = source.whereabouts()
            val last =
                source
                    .locations(LocationPace(7.seconds))
                    .take(10)
                    .toList()
                    .last()
            assertEquals(whereabouts(), last)
        }

    @Test
    fun `short movements are not news`() =
        runTest {
            val seen = source().locations(LocationPace(1.seconds, minDistanceM = 10)).take(3).toList()
            assertTrue(seen.steps().all { it in 9.9..11.1 })
        }

    @Test
    fun `it goes as fast as the scenario`() =
        runTest {
            val seen = source { it.copy(timeScale = 4.0) }.locations(LocationPace(1.seconds)).take(2).toList()
            assertEquals(4.0, seen.steps().single(), 0.1)
        }
}
