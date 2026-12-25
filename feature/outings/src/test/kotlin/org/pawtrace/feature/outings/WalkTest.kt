package org.pawtrace.feature.outings

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.walk.WalkRoute
import org.pawtrace.feature.outings.walk.WalkViewModel
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The way of each one, with its charts (UJ-08). */
@RunWith(AndroidJUnit4::class)
class WalkTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private val ordesa = Outing(OutingId("ordesa"), "Ordesa", Samples.START, subjects = setOf(bench.nala.id))
    private var closed = 0

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun open(subject: SubjectId?) {
        val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
        val viewModel =
            with(bench) { WalkViewModel(ordesa.id.value, subject?.value, maps, subjects, settings, dispatchers) }
        compose.setContent {
            // Without the map, which needs its native code.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                PawTraceTheme { WalkRoute(ordesa.id, subject, { closed++ }, viewModel = viewModel) }
            }
        }
        compose.waitForIdle()
    }

    private fun walkOrdesa() {
        runBlocking { bench.outings.start(ordesa) }
        // Half an hour to the north at 2.4 km/h, 60 metres up.
        bench.hearNala(times = 31, ordesa.id, stepM = 40.0, climbM = 2)
        bench.walk(times = 31, ordesa.id)
        runBlocking { bench.outings.finish(ordesa.id, Samples.START + 1.hours) }
    }

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun hears(text: String) = compose.onNodeWithContentDescription(text).performScrollTo().assertIsDisplayed()

    private fun lookAt(moment: Duration) {
        compose
            .onNode(hasContentDescription(text(R.string.walk_cursor)))
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(moment.inWholeSeconds.toFloat())) }
        compose.waitForIdle()
    }

    @Test
    fun `each chart says its key values, and the cursor those of each moment`() {
        walkOrdesa()
        open(bench.nala.id)
        compose.onNodeWithText("Nala").assertIsDisplayed()
        val map = text(R.string.route_map, "Nala, ${text(R.string.summary_you)}")
        compose.onNodeWithContentDescription(map).assertIsDisplayed()
        val range = text(R.string.summary_altitudes_range, "1,200 m", "1,260 m")
        hears(text(R.string.walk_altitude_chart, range, "1,200 m", "1,260 m"))
        hears(text(R.string.walk_speed_chart, text(R.string.walk_speed_top, "2.4 km/h")))
        sees(text(R.string.walk_hint))

        lookAt(15.minutes)
        val moment = app.momentText(Samples.START + 15.minutes, Samples.START)
        sees(text(R.string.walk_moment, moment, "600 m"))
        compose.onNode(hasText(text(R.string.walk_altitude)) and hasText("1,230 m")).assertExists()
        compose.onNode(hasText(text(R.string.walk_speed)) and hasText("2.4 km/h")).assertExists()
        compose.onNodeWithText(text(R.string.walk_hint)).assertDoesNotExist()
    }

    @Test
    fun `it says how long each kilometre or mile took`() {
        walkOrdesa()
        open(null)
        compose.onNodeWithText(text(R.string.summary_you)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.route_map, text(R.string.summary_you))).assertIsDisplayed()
        // The user walks 2.4 km at 4.8 km/h.
        sees(text(R.string.walk_splits_km))
        compose.onAllNodes(hasText("12:30") and hasText("4.8 km/h")).assertCountEquals(2)
        compose.onNode(hasText("2.4 km") and hasText("05:00")).assertExists()

        runBlocking { bench.settings.set(Defaults.UI_UNITS, Units.IMPERIAL) }
        compose.waitForIdle()
        sees(text(R.string.walk_splits_mile))
        compose.onNode(hasText("1 mi") and hasText("20:07") and hasText("3 mph")).assertExists()
    }

    @Test
    fun `without the altitude it says why, and there are no charts of a single position`() {
        runBlocking { bench.outings.start(ordesa) }
        bench.hearNala(times = 1, ordesa.id)
        open(bench.nala.id)
        compose.onNodeWithText(text(R.string.walk_empty_title)).assertIsDisplayed()
        bench.clock.advanceBy(10.minutes)
        bench.hearNala(times = 11, ordesa.id, stepM = 40.0)
        compose.waitForIdle()
        compose
            .onNode(hasText(text(R.string.walk_altitude)) and hasText(text(R.string.walk_altitude_unknown)))
            .performScrollTo()
            .assertIsDisplayed()
        hears(text(R.string.walk_speed_chart, text(R.string.walk_speed_top, "2.4 km/h")))
        compose.onAllNodesWithText(text(R.string.walk_splits_km)).assertCountEquals(0)
        assertEquals(0, closed)
    }

    @Test
    fun `it closes when the outing does not exist any more, or the animal does not count in it`() {
        walkOrdesa()
        open(bench.bimba.id)
        assertEquals(1, closed)
    }

    @Test
    fun `deleting the outing closes it`() {
        walkOrdesa()
        open(bench.nala.id)
        assertEquals(0, closed)
        runBlocking { bench.outings.delete(ordesa.id) }
        compose.waitForIdle()
        assertEquals(1, closed)
    }
}
