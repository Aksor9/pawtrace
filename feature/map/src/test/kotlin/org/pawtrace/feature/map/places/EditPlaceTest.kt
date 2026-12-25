package org.pawtrace.feature.map.places

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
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
import org.pawtrace.core.domain.place.ZoneKind
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.pawtrace.feature.map.R
import org.pawtrace.feature.map.car
import org.pawtrace.feature.map.farm
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.pawtrace.core.designsystem.R as DesignR

/** The map does not draw here, so its middle is always [middle]. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class EditPlaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val middle = place(1_000.0)
    private val stored = InMemoryPlaceRepository(listOf(farm), listOf(car))
    private val alerts = InMemoryAlertRepository()
    private val locations = FakeLocationSource()
    private val clock = FakeClock(Samples.START)
    private val saved = SavedStateHandle()
    private var isFull = false
    private var closed = 0
    private lateinit var viewModel: EditPlaceViewModel

    /** The phone can run out of space. */
    private val places =
        object : PlaceRepository by stored {
            override suspend fun saveGeofences(geofences: List<Geofence>): AppResult<Unit> =
                if (isFull) AppResult.Err(AppError.Storage("write")) else stored.saveGeofences(geofences)
        }

    /** [distanceM] metres to the north of the sample place. */
    private fun place(distanceM: Double): LatLonE7 = Geodesy.destination(Samples.PLACE, 0.0, distanceM)

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun viewModel(
        kind: PlaceKind,
        id: String?,
    ): EditPlaceViewModel {
        val settings = InMemorySettingsRepository()
        val positions = InMemoryPositionRepository(InMemoryNodeRepository())
        val locator = UserLocator(locations, FakeMeshGateway(), positions, FakeBatterySaver(), settings, clock)
        val inputs = EditPlaceInputs(places, settings, positions, InMemoryMapRegionStore(), locator)
        val keeper = PlaceKeeper(places, alerts, InMemoryTextFiles())
        return EditPlaceViewModel(kind, id, saved, inputs, keeper)
    }

    private fun open(
        kind: PlaceKind,
        id: String? = null,
        isUserKnown: Boolean = true,
    ) {
        viewModel = viewModel(kind, id)
        compose.setContent {
            PawTraceTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    EditPlaceRoute(
                        kind,
                        id,
                        onClose = { closed++ },
                        camera = MapCameraState(MapViewport(middle, zoom = 14.0)),
                        viewModel = viewModel,
                    )
                }
            }
        }
        if (isUserKnown) userIsHere()
        compose.waitForIdle()
    }

    private fun userIsHere() {
        compose.waitForIdle()
        runBlocking { locations.deliver(UserLocation(Samples.PLACE, clock.now(), 5.0)) }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun write(
        field: String,
        value: String,
    ) {
        compose.onNode(hasSetTextAction() and hasText(field)).performScrollTo().performTextReplacement(value)
        compose.waitForIdle()
    }

    private fun save() {
        compose.onNodeWithText(text(R.string.place_save)).performClick()
        compose.waitForIdle()
    }

    private fun clickInDialog(
        @StringRes id: Int,
    ) {
        compose.onNode(hasText(text(id)) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun zones() = runBlocking { stored.geofences.first() }

    private fun markers() = runBlocking { stored.markers.first() }

    private fun radius() = text(DesignR.string.measure_meters)

    @Test
    fun `a new circle is where the map looks, and has a name although the user writes none`() {
        open(PlaceKind.ZONE)
        write(radius(), "5")
        save()
        assertEquals(0, closed)
        write(radius(), "300")
        save()
        assertEquals(1, closed)
        val zone = zones().single { it.id != farm.id }
        assertEquals(text(R.string.zone_name_proposal, 2), zone.name)
        assertEquals(Geofence.Shape.Circle(middle, 300.0), zone.shape)
    }

    @Test
    fun `a polygon needs three corners`() {
        val corners = listOf(place(0.0), place(500.0), Geodesy.destination(place(0.0), 90.0, 500.0))
        open(PlaceKind.ZONE)
        click(text(R.string.zone_polygon))
        click(text(R.string.zone_add_corner))
        save()
        compose.onNodeWithText(text(R.string.zone_few_corners)).performScrollTo().assertIsDisplayed()
        click(text(R.string.zone_remove_corner))
        corners.forEach { viewModel.onEvent(EditPlaceUiEvent.CornerAdded(it)) }
        write(text(R.string.place_name), "Orchard")
        save()
        assertEquals(Geofence.Shape.Polygon(corners), zones().single { it.name == "Orchard" }.shape)
    }

    @Test
    fun `a zone stays where it was if the user does not move the map`() {
        open(PlaceKind.ZONE, farm.id.value)
        write(text(R.string.place_name), "Old farm")
        save()
        assertEquals(farm.copy(name = "Old farm"), zones().single())
    }

    @Test
    fun `the zone of an alert cannot be deleted`() {
        val common = RuleCommon(RuleId("1"), Severity.WARNING)
        runBlocking { alerts.saveRule(AlertRule.GeofenceCrossing(common, farm.id, GeofenceTrigger.EXIT)) }
        open(PlaceKind.ZONE, farm.id.value)
        compose.onNodeWithText(text(R.string.place_used)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.place_delete)).assertDoesNotExist()
        runBlocking { alerts.deleteRule(common.id) }
        click(text(R.string.place_delete))
        clickInDialog(R.string.place_delete)
        assertEquals(emptyList(), zones())
        assertEquals(1, closed)
    }

    @Test
    fun `a new marker is named after what it is`() {
        open(PlaceKind.MARKER)
        click(text(DesignR.string.marker_shelter))
        save()
        val marker = markers().single { it.id != car.id }
        assertEquals(text(DesignR.string.marker_shelter), marker.name)
        assertEquals("shelter", marker.iconKey)
        assertEquals(middle, marker.position)
    }

    @Test
    fun `an old marker goes where the map is only if the user moves it`() {
        open(PlaceKind.MARKER, car.id.value)
        write(text(R.string.place_name), "Blue van")
        save()
        assertEquals(car.copy(name = "Blue van"), markers().single())
        click(text(R.string.place_me))
        save()
        assertEquals(middle, markers().single().position)
    }

    @Test
    fun `a map of the whole world is not a place`() {
        open(PlaceKind.ZONE, isUserKnown = false)
        compose.onNodeWithText(text(R.string.place_save)).assertIsNotEnabled()
        userIsHere()
        compose.onNodeWithText(text(R.string.place_save)).assertIsEnabled()
    }

    @Test
    fun `leaving with changes asks first`() {
        open(PlaceKind.MARKER, car.id.value)
        write(text(R.string.place_name), "Blue van")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        clickInDialog(R.string.place_keep_editing)
        assertEquals(0, closed)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        clickInDialog(R.string.place_discard)
        assertEquals(1, closed)
        assertEquals(listOf(car), markers())
    }

    @Test
    fun `what the user drew survives the death of the process`() {
        open(PlaceKind.ZONE)
        listOf(
            EditPlaceUiEvent.KindChosen(ZoneKind.POLYGON),
            EditPlaceUiEvent.CornerAdded(place(0.0)),
            EditPlaceUiEvent.CornerAdded(place(9.0)),
            EditPlaceUiEvent.NameChanged("Orchard"),
        ).forEach(viewModel::onEvent)
        compose.waitForIdle()
        val before = assertIs<EditPlaceUiState.Form>(viewModel.state.value)
        val reborn = viewModel(PlaceKind.ZONE, id = null)
        val after = runBlocking { reborn.state.first { it is EditPlaceUiState.Form } }
        assertEquals(before.draft, assertIs<EditPlaceUiState.Form>(after).draft)
        assertEquals(true, after.isChanged)
    }

    @Test
    fun `without space it says so, and the user can try again`() {
        isFull = true
        open(PlaceKind.ZONE)
        save()
        assertEquals(0, closed)
        compose.onNodeWithText(text(AppError.Storage("write").message)).performScrollTo().assertIsDisplayed()
        isFull = false
        click(text(DesignR.string.action_retry))
        assertEquals(1, closed)
        assertEquals(2, zones().size)
    }

    @Test
    fun `a place that is gone closes its form`() {
        open(PlaceKind.ZONE, GeofenceId("gone").value)
        assertEquals(1, closed)
    }
}
