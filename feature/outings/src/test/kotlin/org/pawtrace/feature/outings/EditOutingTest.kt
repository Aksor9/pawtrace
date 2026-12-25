package org.pawtrace.feature.outings

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.edit.EditOutingRoute
import org.pawtrace.feature.outings.edit.EditOutingViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** RF-EST-10. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class EditOutingTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private var closings = 0
    private val saved = SavedStateHandle()
    private val ordesa =
        Outing(OutingId("ordesa"), "Ordesa", Samples.START, subjects = setOf(bench.nala.id, bench.bimba.id))

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    private fun open(
        end: Duration? = 2.hours,
        cut: OutingCut = OutingCut(),
        outings: OutingRepository = bench.outings,
    ) {
        runBlocking {
            bench.outings.start(ordesa)
            bench.outings.edit(ordesa.copy(cut = cut))
            if (end != null) bench.outings.finish(ordesa.id, Samples.START + end)
        }
        val viewModel = with(bench) { EditOutingViewModel(ordesa.id.value, saved, outings, subjects, clock) }
        compose.setContent {
            PawTraceTheme { EditOutingRoute(ordesa.id, { closings++ }, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun field(
        @StringRes label: Int,
    ) = compose.onNode(hasText(text(label))).performScrollTo()

    private fun write(
        @StringRes label: Int,
        text: String,
    ) {
        field(label).performTextReplacement(text)
        compose.waitForIdle()
    }

    private fun save() {
        compose.onNodeWithText(text(R.string.edit_outing_save)).performClick()
        compose.waitForIdle()
    }

    private fun period(
        from: Duration,
        until: Duration,
    ): String {
        val (start, end) = listOf(from, until).map { app.momentText(Samples.START + it, Samples.START) }
        return text(R.string.summary_cut, start, end)
    }

    @Test
    fun `the user changes the words, the time and who counts`() {
        open()
        write(R.string.new_outing_name, " Ordesa again ")
        write(R.string.edit_outing_notes, "Fog")
        write(R.string.edit_outing_early, "15")
        write(R.string.edit_outing_late, "20")
        compose.onNodeWithText(period(15.minutes, 100.minutes)).performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText("Bimba")
            .performScrollTo()
            .assertIsOn()
            .performClick()
            .assertIsOff()
        save()
        val cut = OutingCut(Samples.START + 15.minutes, Samples.START + 100.minutes, setOf(bench.bimba.id))
        val expected =
            ordesa.copy(name = "Ordesa again", notes = "Fog", cut = cut, endedAt = Samples.START + 2.hours)
        assertEquals(listOf(expected), bench.all())
        assertEquals(1, closings)
    }

    @Test
    fun `what the user does not touch stays exactly as it was, and everything can come back`() {
        val cut = OutingCut(Samples.START + 90.seconds, subjects = setOf(bench.nala.id))
        open(cut = cut)
        field(R.string.edit_outing_early).assertIsDisplayed()
        compose.onNodeWithText("Nala").performScrollTo().assertIsOff()
        write(R.string.new_outing_name, "")
        save()
        assertEquals(app.dayText(Samples.START), bench.all().single().name)
        assertEquals(cut, bench.all().single().cut)
    }

    @Test
    fun `taking away the cut is also a change`() {
        open(cut = OutingCut(Samples.START + 90.seconds, subjects = setOf(bench.nala.id)))
        write(R.string.edit_outing_early, "0")
        compose.onNodeWithText("Nala").performScrollTo().performClick()
        save()
        assertEquals(OutingCut(), bench.all().single().cut)
    }

    @Test
    fun `something of the outing has to stay`() {
        open()
        val button = compose.onNodeWithText(text(R.string.edit_outing_save))
        write(R.string.edit_outing_early, "121")
        button.assertIsNotEnabled()
        write(R.string.edit_outing_early, "80")
        button.assertIsEnabled()
        write(R.string.edit_outing_late, "40")
        compose.onNodeWithText(text(R.string.edit_outing_too_much)).performScrollTo().assertIsDisplayed()
        button.assertIsNotEnabled()
        write(R.string.edit_outing_late, "39")
        button.assertIsEnabled()
    }

    @Test
    fun `an outing in progress has no end to cut`() {
        bench.clock.advanceBy(30.minutes)
        open(end = null)
        compose.onNodeWithText(text(R.string.edit_outing_late)).assertDoesNotExist()
        write(R.string.edit_outing_early, "31")
        compose.onNodeWithText(text(R.string.edit_outing_save)).assertIsNotEnabled()
        write(R.string.edit_outing_early, "10")
        save()
        assertEquals(OutingCut(Samples.START + 10.minutes), bench.active()?.cut)
    }

    @Test
    fun `an outing that goes away closes the screen, only once`() {
        open()
        runBlocking {
            bench.outings.delete(ordesa.id)
            bench.subjects.save(bench.nala.copy(notes = "Another one"))
        }
        compose.waitForIdle()
        assertEquals(1, closings)
    }

    @Test
    fun `if it cannot be stored, the user can try again without writing it again`() {
        val problem = AppError.Storage("full")
        var isFull = true
        val fragile =
            object : OutingRepository by bench.outings {
                override suspend fun edit(outing: Outing) =
                    if (isFull) AppResult.Err(problem) else bench.outings.edit(outing)
            }
        open(outings = fragile)
        write(R.string.edit_outing_notes, "Fog")
        save()
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        assertTrue("Fog" in saved.get<String>("draft").orEmpty())
        isFull = false
        save()
        assertEquals("Fog", bench.all().single().notes)
        assertEquals(1, closings)
    }
}
