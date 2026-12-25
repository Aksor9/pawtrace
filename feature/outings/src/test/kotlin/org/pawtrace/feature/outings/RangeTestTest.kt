package org.pawtrace.feature.outings

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.range.RangeRoute
import org.pawtrace.feature.outings.range.RangeViewModel
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How far each collar was heard (RF-DIA-03). */
@RunWith(AndroidJUnit4::class)
class RangeTestTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private val ordesa =
        Outing(OutingId("ordesa"), "Ordesa", Samples.START, subjects = setOf(bench.nala.id, bench.bimba.id))
    private var started = 0

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun open(outing: OutingId? = null) {
        val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
        val viewModel =
            with(bench) { RangeViewModel(outing?.value, range, subjects, settings, regions, dispatchers) }
        compose.setContent {
            // Without the map, which needs its native code.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                PawTraceTheme { RangeRoute(outing, { started++ }, {}, viewModel = viewModel) }
            }
        }
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun rowOf(vararg texts: String) =
        compose
            .onNode(
                texts.map { hasText(it) }.reduce {
                    all,
                    one,
                    ->
                    all and one
                },
            ).performScrollTo()
            .assertIsDisplayed()

    @Test
    fun `without an outing it says how to make a test`() {
        open()
        sees(text(R.string.range_empty))
        sees(text(R.string.range_how_walk))
        compose.onNodeWithText(text(R.string.outings_new)).performScrollTo().performClick()
        assertEquals(1, started)
    }

    @Test
    fun `it says how far the collar was heard, and how well at each distance`() {
        runBlocking { bench.outings.start(ordesa) }
        bench.hearFromFar(times = 13, ordesa.id)
        bench.walk(times = 13, ordesa.id)
        open(ordesa.id)
        compose.onNodeWithContentDescription(text(R.string.range_map, "Nala")).assertIsDisplayed()
        rowOf(text(R.string.range_farthest), text(R.string.range_farthest_value, "990 m", -104))
        // The collar did not move.
        compose.onNodeWithText(text(R.string.range_place_user)).performScrollTo().assertIsSelected()
        compose.onNodeWithText(text(R.string.range_place_collar)).performClick().assertIsSelected()
        rowOf(text(R.string.range_band, "0 m", "200 m"), "3", "-82 dBm", "7.0 dB")
        rowOf(text(R.string.range_band, "800 m", "1 km"), "3", "-102 dBm", "-3.0 dB")
        sees(text(R.string.range_lost))
        sees(text(R.string.range_how))
    }

    @Test
    fun `an outing with the name of its day says it once`() {
        val day = app.dayText(ordesa.startedAt)
        runBlocking { bench.outings.start(ordesa.copy(name = day)) }
        bench.hearFromFar(times = 3, ordesa.id)
        open()
        sees(day)
    }

    @Test
    fun `the animal on the screen stays when the app hears another one more times`() {
        runBlocking { bench.outings.start(ordesa) }
        bench.hearFromFar(times = 3, ordesa.id)
        bench.walk(times = 3, ordesa.id)
        open()
        compose.onNodeWithText("Nala").performScrollTo().assertIsSelected()
        bench.hearFromFar(times = 9, ordesa.id, subject = bench.bimba)
        compose.waitForIdle()
        compose.onNodeWithText("Nala").performScrollTo().assertIsSelected()
        val places = listOf("Bimba", "Nala").map { compose.onNodeWithText(it).getBoundsInRoot().left }
        assertTrue(places[0] < places[1], "They are always in the same order")
    }

    @Test
    fun `each collar has its results, and what does not count is not a secret`() {
        runBlocking { bench.outings.start(ordesa) }
        bench.hearFromFar(times = 3, ordesa.id, hopsAway = 1)
        bench.walk(times = 3, ordesa.id)
        open()
        compose.onNodeWithText("Nala").performScrollTo().assertIsSelected()
        sees(text(R.string.range_none))
        sees(app.resources.getQuantityString(R.plurals.range_repeated, 3, 3))
        compose.onNodeWithText("Bimba").performClick().assertIsSelected()
        sees(text(R.string.range_none))
        compose.onNodeWithText(app.resources.getQuantityString(R.plurals.range_repeated, 3, 3)).assertDoesNotExist()
    }
}
