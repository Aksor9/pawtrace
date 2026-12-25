package org.pawtrace.core.domain.outing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.model.Subject
import org.pawtrace.core.testing.contract.Samples
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class DistanceRecorderTest {
    private fun check(test: suspend OutingBench.(settle: () -> Unit) -> Unit) =
        runTest {
            val bench = OutingBench().setUp()
            val recorder = with(bench) { DistanceRecorder(records, outings, locator, settings, clock) }
            backgroundScope.launch { recorder.run() }
            runCurrent()
            bench.test { runCurrent() }
        }

    private suspend fun OutingBench.farthest(): Map<Subject, Int> =
        outings
            .farthest(outing.id)
            .first()
            .map { (id, meters) ->
                listOf(nala, luna).single { it.id == id } to meters.roundToInt()
            }.toMap()

    @Test
    fun `it keeps the longest distance to the user`() =
        check { settle ->
            outings.start(outing)
            settle()
            locate()
            listOf(100.0, 350.0, 200.0).forEach {
                hear(nala, it)
                settle()
                clock.advanceBy(1.minutes)
            }
            assertEquals(mapOf(nala to 350), farthest())
        }

    @Test
    fun `a jump that no dog can make does not count`() =
        check { settle ->
            outings.start(outing)
            settle()
            locate()
            listOf(100.0, 9_000.0, 200.0).forEach {
                hear(nala, it)
                settle()
                clock.advanceBy(1.minutes)
            }
            assertEquals(mapOf(nala to 200), farthest())
        }

    @Test
    fun `an old position says nothing about where the user was then`() =
        check { settle ->
            outings.start(outing)
            settle()
            hear(nala, 300.0)
            settle()
            clock.advanceBy(1.hours)
            locate()
            settle()
            assertEquals(emptyMap(), farthest())
        }

    @Test
    fun `the GPS only works during an outing`() =
        check { settle ->
            assertFalse(phone.isOn)
            hear(nala, 300.0)
            outings.start(outing.copy(startedAt = Samples.START + 1.minutes))
            settle()
            assertTrue(phone.isOn)
            locate()
            settle()
            // That position is from before.
            assertEquals(emptyMap(), farthest())
            outings.finish(outing.id, Samples.START + 1.hours)
            settle()
            assertFalse(phone.isOn)
        }
}
