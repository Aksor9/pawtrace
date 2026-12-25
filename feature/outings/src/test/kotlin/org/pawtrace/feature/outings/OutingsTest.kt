package org.pawtrace.feature.outings

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.list.OutingsRoute
import org.pawtrace.feature.outings.list.OutingsViewModel
import org.pawtrace.feature.outings.summary.SummaryRoute
import org.pawtrace.feature.outings.summary.SummaryViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The list and the summary. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class OutingsTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private val opened = mutableListOf<String>()
    private val ordesa = Outing(OutingId("ordesa"), "Ordesa", Samples.START, subjects = setOf(bench.nala.id))

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    private fun openList() {
        val viewModel = with(bench) { OutingsViewModel(outings, keeper, subjects, settings, clock) }
        val links =
            OutingsLinks(
                onNew = { opened += "new" },
                onOpen = { opened += it.value },
                onShowMap = { opened += "map" },
            )
        compose.setContent { PawTraceTheme { OutingsRoute(links, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun openSummary(outings: OutingRepository = bench.outings) {
        val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
        val viewModel =
            with(bench) { SummaryViewModel(ordesa.id.value, journal, outings, settings, clock, dispatchers) }
        compose.setContent {
            PawTraceTheme {
                SummaryRoute(ordesa.id, { opened += "export" }, { opened += "closed" }, viewModel = viewModel)
            }
        }
        compose.waitForIdle()
    }

    private fun startOrdesa() = runBlocking { bench.outings.start(ordesa) }

    private fun finishOrdesa() = runBlocking { bench.outings.finish(ordesa.id, Samples.START + 2.hours) }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun answer(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    @Test
    fun `the first time it explains what an outing is for`() {
        openList()
        compose.onNodeWithText(text(R.string.outings_none)).assertIsDisplayed()
        click(text(R.string.outings_new))
        assertEquals(listOf("new"), opened)
    }

    @Test
    fun `the active outing can be followed, and there is no way to start another one`() {
        startOrdesa()
        bench.clock.advanceBy(80.minutes)
        openList()
        compose.onNodeWithText("Ordesa").assertIsDisplayed()
        compose.onNodeWithText("1 h 20 min", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Nala").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.outings_new)).assertDoesNotExist()
        click(text(R.string.outings_map))
        click(text(R.string.outings_progress))
        assertEquals(listOf("map", "ordesa"), opened)
    }

    @Test
    fun `an outing ends only if the user is sure, and then shows its summary`() {
        startOrdesa()
        bench.clock.advanceBy(2.hours)
        openList()
        click(text(R.string.outings_end))
        answer(text(R.string.outings_end_no))
        assertNotNull(bench.active())
        click(text(R.string.outings_end))
        answer(text(R.string.outings_end))
        assertNull(bench.active())
        assertEquals(listOf("ordesa"), opened)
        compose.onNodeWithText("${app.dayText(Samples.START)} · 2 h 0 min · Nala").assertIsDisplayed()
        click("Ordesa")
        assertEquals(listOf("ordesa", "ordesa"), opened)
    }

    @Test
    fun `the summary says how far each animal went and how good the numbers are`() {
        startOrdesa()
        bench.hearNala(times = 31, ordesa.id)
        runBlocking {
            bench.outings.noteDistance(ordesa.id, bench.nala.id, 1_240.0)
            val details = AlertDetails.Distance(distanceM = 1_240, limitM = 300)
            bench.alerts.record(
                AlertEvent(
                    AlertEventId("1"),
                    RuleId("leash"),
                    Severity.CRITICAL,
                    Samples.START,
                    bench.nala.id,
                    ordesa.id,
                    details = details,
                ),
            )
        }
        finishOrdesa()
        openSummary()
        sees("2 h 0 min")
        sees("Nala")
        compose.onNodeWithText("1.2").performScrollTo().assertIsDisplayed()
        sees(text(R.string.summary_quality, "31 positions", "60 s", 25))
        sees(text(R.string.summary_minimum))
        compose.onNodeWithText("Nala is far away", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.summary_active)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.summary_export)).performScrollTo().performClick()
        assertEquals(listOf("export"), opened)
    }

    @Test
    fun `it also says that nothing arrived, that the app was closed or that the outing goes on`() {
        startOrdesa()
        runBlocking {
            bench.outings.openGap(ordesa.id, Samples.START)
            bench.outings.closeGap(ordesa.id, Samples.START + 12.minutes)
        }
        bench.clock.advanceBy(1.hours)
        openSummary()
        sees(text(R.string.summary_active))
        sees(text(R.string.summary_interruption, "12 min"))
        sees(text(R.string.summary_no_positions))
        sees(text(R.string.summary_no_alerts))
        compose.onNodeWithText(text(R.string.summary_minimum)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.summary_export)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.summary_delete)).assertDoesNotExist()
    }

    @Test
    fun `deleting an outing asks first and closes its summary`() {
        startOrdesa()
        finishOrdesa()
        val problem = AppError.Storage("full")
        var isFull = true
        val fragile =
            object : OutingRepository by bench.outings {
                override suspend fun delete(id: OutingId) =
                    if (isFull) AppResult.Err(problem) else bench.outings.delete(id)
            }
        openSummary(fragile)
        compose.onNodeWithText(text(R.string.summary_delete)).performScrollTo()
        click(text(R.string.summary_delete))
        answer(text(R.string.summary_keep))
        assertEquals(emptyList(), opened)
        click(text(R.string.summary_delete))
        answer(text(R.string.summary_delete))
        sees(text(problem.message))
        assertEquals(1, bench.all().size)

        isFull = false
        click(text(problem.suggestedAction.label))
        answer(text(R.string.summary_delete))
        assertEquals(emptyList(), bench.all())
        assertEquals(listOf("closed"), opened)
    }
}
