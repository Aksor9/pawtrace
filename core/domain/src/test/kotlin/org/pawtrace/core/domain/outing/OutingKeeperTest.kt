package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Outing
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class OutingKeeperTest {
    private fun check(test: suspend OutingBench.() -> Unit) = runTest { OutingBench().setUp().test() }

    private suspend fun OutingBench.start(): Outing =
        assertIs<AppResult.Ok<Outing>>(keeper.start(" Ordesa ", setOf(nala.id))).value

    @Test
    fun `an outing starts now and is the active one`() =
        check {
            val outing = start()
            assertEquals("Ordesa", outing.name)
            assertEquals(Samples.START, outing.startedAt)
            assertEquals(setOf(nala.id), outing.subjects)
            assertEquals(outing, outings.active.first())
        }

    /** REV-09. */
    @Test
    fun `a second outing cannot start while another one is active`() =
        check {
            val first = start()
            clock.advanceBy(1.hours)
            assertEquals(AppResult.Err(AppError.OutingInProgress), keeper.start("Aneto", setOf(luna.id)))
            assertEquals(listOf(first), outings.outings.first())

            assertEquals(AppResult.Ok(Unit), keeper.finish(first))
            assertNull(outings.active.first())
            assertIs<AppResult.Ok<Outing>>(keeper.start("Aneto", setOf(luna.id)))
        }

    @Test
    fun `the last minutes before the start can be part of it`() =
        check {
            settings.set(Defaults.OUTING_INCLUDE_PREVIOUS_MIN, 15)
            hear(nala, 0.0)
            clock.advanceBy(10.minutes)
            hear(nala, 100.0)
            clock.advanceBy(10.minutes)
            val outing = start()
            assertEquals(Samples.START + 5.minutes, outing.startedAt)
            val taken = positions.ofOuting(outing.id).first().map { it.fixTime }
            assertEquals(listOf(Samples.START + 10.minutes), taken)
        }

    @Test
    fun `how many minutes can be said only for this outing`() =
        check {
            settings.set(Defaults.OUTING_INCLUDE_PREVIOUS_MIN, 15)
            val outing = assertIs<AppResult.Ok<Outing>>(keeper.start("Ordesa", setOf(nala.id), previousMin = 0)).value
            assertEquals(Samples.START, outing.startedAt)
        }

    @Test
    fun `but not those of the previous outing`() =
        check {
            val first = start()
            clock.advanceBy(1.hours)
            keeper.finish(first)
            clock.advanceBy(5.minutes)
            settings.set(Defaults.OUTING_INCLUDE_PREVIOUS_MIN, 15)
            assertEquals(Samples.START + 1.hours, start().startedAt)
        }

    @Test
    fun `an outing never ends before it starts, even if the clock goes back`() =
        check {
            val outing = start()
            clock.setTo(Samples.START - 1.hours)
            assertEquals(AppResult.Ok(Unit), keeper.finish(outing))
            assertEquals(outing.copy(endedAt = outing.startedAt), outings.outings.first().single())
        }

    @Test
    fun `an outing needs a name`() =
        check {
            assertIs<AppError.InvalidInput>(assertIs<AppResult.Err>(keeper.start(" ", setOf(nala.id))).error)
            assertNull(outings.active.first())
        }
}
