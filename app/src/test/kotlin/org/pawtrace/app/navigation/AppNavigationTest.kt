package org.pawtrace.app.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    class Screen : ViewModel()

    private val restoration = StateRestorationTester(compose)
    private val screens = mutableSetOf<Screen>()

    private fun show(showsUnfinished: Boolean = true) =
        restoration.setContent {
            PawTraceTheme {
                AppNavigation(
                    showsUnfinished,
                    FeatureScreens(
                        map = { onConnectionClick, onAddSubject -> Map(onConnectionClick, onAddSubject) },
                        subjects = { onOpen -> Animals(onOpen) },
                        editSubject = { id, onClose, onEditSpecies -> EditAnimal(id, onClose, onEditSpecies) },
                        species = { Button(it) { Text("Leave the species") } },
                        gateways = { Button(it) { Text("Leave the gateways") } },
                    ),
                )
            }
        }

    @Composable
    private fun Map(
        onConnectionClick: (() -> Unit)?,
        onAddSubject: () -> Unit,
    ) {
        screens += viewModel<Screen>()
        var touches by rememberSaveable { mutableIntStateOf(0) }
        Column {
            Button({ touches++ }) { Text("Touched $touches") }
            onConnectionClick?.let { Button(it) { Text("Connected") } }
            Button(onAddSubject) { Text("Add from the map") }
        }
    }

    @Composable
    private fun Animals(onOpen: (SubjectId?) -> Unit) =
        Column {
            Button({ onOpen(null) }) { Text("Add") }
            Button({ onOpen(SubjectId("nala")) }) { Text("Nala") }
        }

    @Composable
    private fun EditAnimal(
        id: SubjectId?,
        onClose: () -> Unit,
        onEditSpecies: () -> Unit,
    ) = Column {
        Text("Editing ${id?.value ?: "a new one"}")
        Button(onClose) { Text("Close") }
        Button(onEditSpecies) { Text("Species") }
    }

    private fun tab(name: String) = compose.onNode(hasText(name) and isSelectable())

    private fun goBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun `each tab comes back as the user left it`() {
        show()
        tab("Map").assertIsSelected()
        compose.onNodeWithText("Touched 0").performClick()
        tab("More").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Coming soon").assertIsDisplayed()

        tab("Map").performClick()
        compose.onNodeWithText("Touched 1").assertIsDisplayed()
        assertEquals(1, screens.size, "The map keeps its view model")

        tab("More").performClick()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNodeWithText("Coming soon").assertIsDisplayed()
        tab("More").assertIsSelected()
    }

    @Test
    fun `the place of the user survives the end of the process`() {
        show()
        compose.onNodeWithText("Touched 0").performClick()
        tab("Outings").performClick()
        restoration.emulateSavedInstanceStateRestore()
        tab("Outings").assertIsSelected()
        tab("Map").performClick()
        compose.onNodeWithText("Touched 1").assertIsDisplayed()
    }

    @Test
    fun `touching the open tab goes back to its first screen`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Alerts").performClick()
        compose.onNodeWithText("Coming soon").assertIsDisplayed()
        tab("More").performClick()
        compose.onNodeWithText("Gateways").assertIsDisplayed()
        compose.onNodeWithText("Coming soon").assertDoesNotExist()
    }

    @Test
    fun `the state of the connection opens the gateways, and going back leads to the map`() {
        show()
        compose.onNodeWithText("Connected").performClick()
        tab("More").assertIsSelected()
        compose.onNodeWithText("Leave the gateways").performClick()
        compose.onNodeWithText("Offline maps").assertIsDisplayed()
        goBack()
        tab("Map").assertIsSelected()
        goBack()
        compose.waitForIdle()
        assertTrue(compose.activity.isFinishing)
    }

    @Test
    fun `an animal opens with its form, and from there the species`() {
        show()
        tab("Animals").performClick()
        compose.onNodeWithText("Nala").performClick()
        compose.onNodeWithText("Editing nala").assertIsDisplayed()
        compose.onNodeWithText("Species").performClick()
        compose.onNodeWithText("Leave the species").performClick()
        compose.onNodeWithText("Editing nala").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("Editing a new one").assertIsDisplayed()
        tab("Animals").assertIsSelected()
    }

    @Test
    fun `the map without animals leads to adding one`() {
        show()
        compose.onNodeWithText("Add from the map").performClick()
        tab("Animals").assertIsSelected()
        compose.onNodeWithText("Editing a new one").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Nala").assertIsDisplayed()
        goBack()
        tab("Map").assertIsSelected()
    }

    @Test
    fun `a published version only offers what works`() {
        show(showsUnfinished = false)
        compose.onNodeWithText("Touched 0").assertIsDisplayed()
        compose.onNodeWithText("Animals").assertIsDisplayed()
        compose.onNodeWithText("Outings").assertDoesNotExist()
        tab("More").performClick()
        compose.onNodeWithText("Gateways").assertIsDisplayed()
        compose.onNodeWithText("Offline maps").assertDoesNotExist()
    }
}
