package org.pawtrace.feature.share

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.share.export.ExportTracksRoute
import org.pawtrace.feature.share.export.ExportTracksUiEvent
import org.pawtrace.feature.share.export.ExportTracksViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class ExportTracksTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val phone = Phone()
    private val files = phone.files.files
    private lateinit var viewModel: ExportTracksViewModel

    private fun open(
        outing: String? = null,
        part: ClosedRange<Instant>? = null,
    ) {
        viewModel = ExportTracksViewModel(outing, part, phone.export, phone.subjects, phone.outings)
        compose.setContent {
            PawTraceTheme { ExportTracksRoute(outing?.let(::OutingId), {}, viewModel = viewModel) }
        }
    }

    private fun goOut() {
        listOf("Nala", "Luna", "Kira").forEachIndexed { index, name -> phone.addAnimal(name, collar = 7L + index) }
        phone.goOut("Peña", mapOf("Nala" to 3, "Luna" to 2))
    }

    @Test
    fun `an outing goes to a file with all its animals, or with one`() {
        goOut()
        open("Peña")
        compose.onNodeWithText("Peña").assertIsDisplayed()
        compose.onNodeWithText("Kira").assertDoesNotExist()
        compose.onNodeWithText(compose.text(R.string.export_all)).assertIsSelected()
        compose.click(R.string.export_save)
        val asked = compose.answer("content://cloud/all")
        assertEquals("Peña-2026-01-01.gpx", asked.getStringExtra(Intent.EXTRA_TITLE))
        assertEquals("application/gpx+xml", asked.type)
        compose.shows(compose.text(R.string.export_saved))
        assertTrue(listOf("<gpx", "Nala", "Luna").all { it in files.getValue("content://cloud/all") })

        compose.click("Luna")
        compose.onNodeWithText(compose.text(R.string.export_saved)).assertDoesNotExist()
        compose.click(R.string.export_csv)
        compose.click(R.string.export_save)
        assertEquals("text/csv", compose.answer("content://cloud/one").type)
        val table = files.getValue("content://cloud/one")
        assertTrue("Luna" in table)
        assertFalse("Nala" in table)
        assertEquals(3, table.trim().lines().size, "The titles and its two positions")
    }

    @Test
    fun `a part of an outing goes to a file alone`() {
        goOut()
        val part = Samples.START + 1.minutes..Samples.START + 10.minutes
        open("Peña", part)
        val (start, end) = listOf(part.start, part.endInclusive).map { compose.activity.momentText(it, part.start) }
        compose.onNodeWithText(compose.text(R.string.export_part, start, end)).assertIsDisplayed()
        compose.click(R.string.export_csv)
        compose.click(R.string.export_save)
        compose.answer("content://cloud/part")
        val rows = files.getValue("content://cloud/part").trim().lines()
        assertEquals(listOf("Luna", "Nala", "Nala"), rows.drop(1).map { it.substringBefore(',') }, "Not the first ones")
    }

    @Test
    fun `an animal goes to a file with everything that is stored about it`() {
        goOut()
        open()
        compose.onNodeWithText(compose.text(R.string.export_all)).assertDoesNotExist()
        compose.onNodeWithText("Kira").assertIsSelected()
        compose.click(R.string.export_save)
        compose.shows(compose.text(R.string.export_nothing))

        compose.click("Nala")
        compose.click(R.string.export_geojson)
        compose.click(R.string.export_save)
        assertEquals("Nala-2026-01-01.geojson", compose.answer("content://cloud/7").getStringExtra(Intent.EXTRA_TITLE))
        assertTrue("FeatureCollection" in files.getValue("content://cloud/7"))
    }

    @Test
    fun `the user can regret it, or choose a place that is not there`() {
        goOut()
        open("Peña")
        compose.click(R.string.export_save)
        compose.answer(result = Activity.RESULT_CANCELED)
        assertEquals(emptyMap(), files.toMap())
        compose.click(R.string.export_save)
        // The file picker of some phones gives nothing.
        compose.answer("")
        compose.shows(compose.text(DesignR.string.error_gen_003))
    }

    @Test
    fun `it says that there is nothing to export`() {
        open("gone")
        compose.onNodeWithText(compose.text(R.string.export_empty)).assertIsDisplayed()
        goOut()
        compose.onNodeWithText(compose.text(R.string.export_empty)).assertIsDisplayed()
    }

    @Test
    fun `a file that another life of the app asked for has nothing`() {
        goOut()
        open("Peña")
        viewModel.onEvent(ExportTracksUiEvent.FileChosen("content://cloud/7"))
        compose.shows(compose.text(R.string.share_interrupted))
    }

    @Test
    fun `an animal of the archive is still there, after the others`() {
        phone.addAnimal("Zar", collar = 7)
        runBlocking { phone.subjects.save(Samples.subject("Ada", "Ada").copy(archived = true)) }
        open()
        compose.onNodeWithText("Zar").assertIsSelected()
        compose.onNodeWithText("Ada").assertIsDisplayed()
    }
}
