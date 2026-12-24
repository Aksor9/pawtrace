package org.pawtrace.feature.subjects

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.subjects.species.SpeciesRoute
import org.pawtrace.feature.subjects.species.SpeciesViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import org.pawtrace.core.designsystem.R as DesignR

/**
 * The catalogue of species, which the user can change (RF-ANI-01).
 *
 * In a wider screen, the windows of Robolectric ignore the width that a dialog with a text field asks for,
 * and measure it again for ever.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class SpeciesTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = InMemorySubjectRepository()

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    private fun open(repository: SubjectRepository = this.repository) {
        runBlocking {
            repository.saveSpecies(Animals.dog)
            repository.saveSpecies(Animals.horse)
            repository.save(Animals.nala)
        }
        val viewModel = SpeciesViewModel(repository, InMemorySettingsRepository())
        compose.setContent { PawTraceTheme { SpeciesRoute({}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun write(
        @StringRes field: Int,
        value: String,
    ) = compose.onNode(hasSetTextAction() and hasText(text(field))).performScrollTo().performTextReplacement(value)

    private fun clickInDialog(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun stored(): List<Species> = runBlocking { repository.species.first() }

    @Test
    fun `a species can be added`() {
        open()
        compose.onNodeWithText(text(R.string.species_add)).performClick()
        compose.onNodeWithText(text(R.string.subjects_save)).assertIsNotEnabled()
        write(R.string.name, " Goat ")
        compose.onNodeWithContentDescription(text(DesignR.string.icon_bell)).performScrollTo().performClick()
        clickInDialog(text(R.string.subjects_save))
        val goat = stored().single { it.name == "Goat" }
        assertEquals("bell" to null, goat.iconKey to goat.maxSpeedKmh)
        compose.onNodeWithText("Goat").assertIsDisplayed()
    }

    @Test
    fun `its speed has limits, and is that of the general settings if it is empty`() {
        open()
        compose.onNodeWithText(text(R.string.species_speed_value, 50), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Horse").performClick()
        write(R.string.species_speed, "121")
        compose.onNodeWithText(text(R.string.subjects_save)).assertIsNotEnabled()
        write(R.string.species_speed, "60")
        clickInDialog(text(R.string.subjects_save))
        assertEquals(60, stored().single { it.id == Animals.horse.id }.maxSpeedKmh)

        compose.onNodeWithText("Horse").performClick()
        write(R.string.species_speed, "")
        clickInDialog(text(R.string.subjects_save))
        assertEquals(null, stored().single { it.id == Animals.horse.id }.maxSpeedKmh)
    }

    @Test
    fun `only a species that no animal has can be deleted`() {
        open()
        compose.onNodeWithText("Dog").performClick()
        compose.onNodeWithText(text(R.string.species_delete)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(DesignR.string.error_gen_004)).assertIsDisplayed()
        compose.onNodeWithText("Horse").performClick()
        compose.onNodeWithText(text(R.string.species_delete)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(Animals.dog), stored())
        compose.onNodeWithText(text(DesignR.string.error_gen_004)).assertDoesNotExist()
    }

    @Test
    fun `what could not be stored can be tried again`() {
        val problem = AppError.Storage("full")
        var isFull = true
        val fragile =
            object : SubjectRepository by repository {
                override suspend fun deleteSpecies(id: SpeciesId) =
                    if (isFull) AppResult.Err(problem) else repository.deleteSpecies(id)
            }
        open(fragile)
        compose.onNodeWithText("Horse").performClick()
        compose.onNodeWithText(text(R.string.species_delete)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        isFull = false
        compose.onNodeWithText(text(problem.suggestedAction.label)).performClick()
        compose.waitForIdle()
        assertEquals(listOf(Animals.dog), stored())
    }
}
