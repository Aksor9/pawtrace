package org.pawtrace.feature.map.places

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.place.PlaceKeeper
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.feature.map.R
import org.pawtrace.feature.map.car
import org.pawtrace.feature.map.farm
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class PlacesTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val places = InMemoryPlaceRepository(listOf(farm), listOf(car))
    private val opened = mutableListOf<String>()
    private val keeper =
        PlaceKeeper(places, InMemoryAlertRepository()) { address ->
            if (address == FILE) AppResult.Ok(ZONES) else AppResult.Err(AppError.NotFound("file"))
        }
    private val viewModel = PlacesViewModel(keeper, places, InMemorySettingsRepository())

    private fun text(id: Int) = context.getString(id)

    private fun open() {
        val links =
            PlacesLinks(
                onBack = {},
                onOpenZone = { opened += "zone ${it?.value}" },
                onOpenMarker = { opened += "marker ${it?.value}" },
            )
        compose.setContent { PawTraceTheme { PlacesRoute(links, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun `every place opens, and there can be new ones`() {
        open()
        click("Farm")
        click(text(R.string.places_new_zone))
        click("Red van")
        click(text(R.string.places_new_marker))
        assertEquals(listOf("zone farm", "zone null", "marker car", "marker null"), opened)
    }

    @Test
    fun `the zones of a file join the others`() {
        open()
        viewModel.onFilePicked("content://gone", nameless = "Zone")
        compose.waitForIdle()
        compose.onNodeWithText(text(AppError.NotFound("file").message)).performScrollTo().assertIsDisplayed()

        viewModel.onFilePicked(FILE, nameless = "Zone")
        compose.waitForIdle()
        val done = context.resources.getQuantityString(R.plurals.places_imported, 1, 1)
        compose.onNodeWithText(done).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Zone").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("Farm", "Zone"), runBlocking { places.geofences.first() }.map { it.name })
    }

    private companion object {
        const val FILE = "content://zones"
        const val ZONES = """{"type":"Polygon","coordinates":[[[0,42],[0.1,42],[0.1,42.1],[0,42]]]}"""
    }
}
