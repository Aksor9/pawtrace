package org.pawtrace.feature.map.measure

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.feature.map.car
import org.pawtrace.feature.map.places.EditPlaceInputs
import org.robolectric.annotation.Config

/** The map does not draw here, so its middle is where each test says. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class MeasureTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = InMemorySettingsRepository()
    private val saved = SavedStateHandle()

    private fun viewModel(): MeasureViewModel {
        val positions = InMemoryPositionRepository(InMemoryNodeRepository())
        val clock = FakeClock(Samples.START)
        val locator =
            UserLocator(FakeLocationSource(), FakeMeshGateway(), positions, FakeBatterySaver(), settings, clock)
        val places = InMemoryPlaceRepository(emptyList(), listOf(car))
        return MeasureViewModel(saved, EditPlaceInputs(places, settings, positions, InMemoryMapRegionStore(), locator))
    }

    private fun open(
        middle: LatLonE7,
        viewModel: MeasureViewModel = viewModel(),
    ) {
        compose.setContent {
            PawTraceTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    MeasureRoute({}, MapCameraState(MapViewport(middle, zoom = 14.0)), viewModel = viewModel)
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `it measures from the point that the user fixes`() {
        open(Samples.PLACE)
        compose
            .onNodeWithText(
                "Move the map until the cross is on the first point",
                substring = true,
            ).assertIsDisplayed()
        compose.onNodeWithText("Measure from here").performClick()
        compose.onNodeWithText("0 m").assertIsDisplayed()
    }

    @Test
    fun `it says how far the middle of the map is and which way, also after the death of the app`() {
        viewModel().measureFrom(Samples.PLACE)
        open(Geodesy.destination(Samples.PLACE, 45.0, 1_240.0))
        compose.onNodeWithText("1.2 km · to the northeast").assertIsDisplayed()
    }

    @Test
    fun `it uses the units of the user`() {
        runBlocking { settings.set(Defaults.UI_UNITS, Units.IMPERIAL) }
        viewModel().measureFrom(Samples.PLACE)
        open(Geodesy.destination(Samples.PLACE, 180.0, 100.0))
        compose.onNodeWithText("328 ft · to the south").assertIsDisplayed()
    }
}
