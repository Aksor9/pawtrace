package org.pawtrace.feature.outings

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.replay.ReplayRoute
import org.pawtrace.feature.outings.replay.ReplayUiState
import org.pawtrace.feature.outings.replay.ReplayViewModel
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

/** An outing seen again (RF-SAL-04). */
@RunWith(AndroidJUnit4::class)
class ReplayTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private val ordesa =
        Outing(OutingId("ordesa"), "Ordesa", Samples.START, subjects = setOf(bench.nala.id, bench.bimba.id))
    private var closed = 0
    private val exported = mutableListOf<ClosedRange<Instant>?>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val phone = TestLifecycleOwner(Lifecycle.State.RESUMED, UnconfinedTestDispatcher())
    private lateinit var viewModel: ReplayViewModel

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    /** Half an hour in an outing of an hour. Nobody hears Bimba, who has no collar. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun open() {
        runBlocking { bench.outings.start(ordesa) }
        bench.hearNala(times = 31, ordesa.id, stepM = 40.0)
        bench.walk(times = 31, ordesa.id)
        runBlocking { bench.outings.finish(ordesa.id, Samples.START + 1.hours) }
        val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
        viewModel = with(bench) { ReplayViewModel(ordesa.id.value, maps, subjects, settings, dispatchers) }
        val links = ReplayLinks({ closed++ }, { exported += it })
        compose.setContent {
            // Without the map, which needs its native code.
            CompositionLocalProvider(LocalInspectionMode provides true, LocalLifecycleOwner provides phone) {
                PawTraceTheme { ReplayRoute(ordesa.id, links, viewModel = viewModel) }
            }
        }
        compose.waitForIdle()
    }

    private val state get() = assertIs<ReplayUiState.Content>(viewModel.state.value)

    private fun click(
        @StringRes id: Int,
    ) {
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** From the start of the part that is on the screen. */
    private fun lookAt(moment: Duration) {
        compose
            .onNode(hasContentDescription(text(R.string.replay_moment)))
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(moment.inWholeSeconds.toFloat())) }
        compose.waitForIdle()
    }

    private fun pass(time: Duration) {
        ShadowLooper.idleMainLooper(time.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        compose.waitForIdle()
    }

    private fun momentText(after: Duration) = app.momentText(Samples.START + after, Samples.START)

    @Test
    fun `each moment has what was known then`() {
        open()
        val names = "Nala, ${text(R.string.summary_you)}"
        compose.onNodeWithContentDescription(text(R.string.route_map, names)).assertIsDisplayed()
        lookAt(10.minutes)
        compose.onNodeWithText(momentText(10.minutes)).assertIsDisplayed()
        val nala = hasText("Nala")
        compose.onNode(nala and hasText(text(DesignR.string.freshness_live))).performScrollTo().assertIsDisplayed()
        // 400 metres to the north, and the user 800 to the east.
        compose.onNode(nala and hasText(text(R.string.replay_covered, "400 m"))).assertExists()
        compose.onNode(nala and hasText(text(R.string.replay_away, "894 m"))).assertExists()
        compose.onNode(hasText("Bimba") and hasText(text(R.string.replay_not_yet))).assertExists()

        lookAt(59.minutes)
        compose.onNode(nala and hasText(text(DesignR.string.freshness_stale))).assertExists()
        compose.onNode(nala and hasText(text(R.string.replay_covered, "1.2 km"))).assertExists()
        // The phone does not know where the user was after its last position.
        assertEquals(null, state.user)
        val spoken = "${momentText(59.minutes)}, ${text(R.string.replay_elapsed, "59 min")}"
        compose.onNode(hasStateDescription(spoken)).assertExists()
    }

    @Test
    fun `it goes on by itself, as fast as the user wants`() {
        open()
        assertEquals(Samples.START, state.moment)
        click(R.string.replay_play)
        // A minute each second.
        pass(3.seconds)
        assertEquals(Samples.START + 3.minutes, state.moment)
        click(R.string.replay_faster)
        compose.onNodeWithText(text(R.string.replay_speed, 120)).assertExists()
        pass(1.seconds)
        assertEquals(Samples.START + 5.minutes, state.moment)
        click(R.string.replay_pause)
        pass(1.seconds)
        assertEquals(Samples.START + 5.minutes, state.moment)
        assertEquals(120, runBlocking { bench.settings.settings.first() }[Defaults.UI_REPLAY_SPEED])
    }

    @Test
    fun `the speed stays between its limits`() {
        open()
        repeat(2) { click(R.string.replay_slower) }
        compose.onNodeWithText(text(R.string.replay_speed, 15)).assertExists()
        compose.onNodeWithText(text(R.string.replay_slower)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.replay_faster)).assertIsEnabled()
        compose.onNodeWithContentDescription(text(R.string.replay_speed_text, 15)).assertExists()
    }

    @Test
    fun `it stops at the end, and then starts again`() {
        open()
        lookAt(59.minutes + 30.seconds)
        click(R.string.replay_play)
        pass(2.seconds)
        assertEquals(Samples.START + 1.hours, state.moment)
        click(R.string.replay_play)
        pass(1.seconds)
        assertEquals(Samples.START + 1.minutes, state.moment)
    }

    @Test
    fun `it waits for the user when they go to another app`() {
        open()
        click(R.string.replay_play)
        pass(200.milliseconds)
        phone.currentState = Lifecycle.State.CREATED
        phone.currentState = Lifecycle.State.RESUMED
        pass(1.seconds)
        assertEquals(Samples.START + 12.seconds, state.moment)
        compose.onNodeWithText(text(R.string.replay_play)).assertExists()
    }

    @Test
    fun `the user can see and export only a part of it`() {
        open()
        // There is nothing before the start.
        compose.onNodeWithText(text(R.string.replay_from_here)).performScrollTo().assertIsNotEnabled()
        lookAt(10.minutes)
        click(R.string.replay_from_here)
        lookAt(10.minutes)
        click(R.string.replay_until_here)
        val part = Samples.START + 10.minutes..Samples.START + 20.minutes
        assertEquals(part, state.part)
        val (from, until) = listOf(10.minutes, 20.minutes).map(::momentText)
        compose.onNodeWithText(text(R.string.replay_part_of, from, until)).assertExists()
        assertEquals(
            11,
            state.routes.animals
                .getValue(bench.nala.id)
                .points.size,
        )
        click(R.string.summary_export)
        click(R.string.replay_whole)
        assertEquals(Samples.START..Samples.START + 1.hours, state.part)
        assertEquals(Samples.START + 20.minutes, state.moment, "It stays where it was")
        click(R.string.summary_export)
        assertEquals(listOf(part, null), exported)
    }

    @Test
    fun `each animal can leave the map`() {
        open()
        val nala = compose.onNode(hasText("Nala"))
        nala.performScrollTo().assertIsOn().performClick()
        compose.waitForIdle()
        nala.assertIsOff()
        val you = text(R.string.summary_you)
        compose.onNodeWithContentDescription(text(R.string.route_map, you)).assertExists()
        compose.onNode(hasText("Nala") and hasText(text(R.string.replay_covered, "0 m"))).assertExists()
        nala.performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.route_map, "Nala, $you")).assertExists()
    }

    @Test
    fun `it closes when the outing does not exist any more`() {
        open()
        assertEquals(0, closed)
        runBlocking { bench.outings.delete(ordesa.id) }
        compose.waitForIdle()
        assertEquals(1, closed)
    }
}
