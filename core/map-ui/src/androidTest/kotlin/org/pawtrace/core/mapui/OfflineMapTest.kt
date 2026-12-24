package org.pawtrace.core.mapui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.MapTap
import org.pawtrace.core.mapui.content.SubjectMarker
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The map in a real Android, because MapLibre is native code. */
@RunWith(AndroidJUnit4::class)
class OfflineMapTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val valley = LatLonE7.ofDegrees(42.6955, 0.8520)
    private val camera = MapCameraState()
    private var theme by mutableStateOf(ThemeMode.LIGHT)
    private var background = 0
    private val taps = mutableListOf<MapTap>()
    private var gestures = 0

    private fun show(content: MapContent) =
        compose.setContent {
            PawTraceTheme(theme) {
                background = MapColors.current.background.toArgb()
                Box(Modifier.fillMaxSize()) {
                    OfflineMap(camera, "Map", content = content, onTap = { taps += it }, onGesture = { gestures++ })
                    ScaleBar(
                        camera.viewport.metersPerDp,
                        Units.METRIC,
                        Modifier.align(Alignment.BottomStart).padding(16.dp),
                    )
                }
            }
        }

    @Test
    fun without_network_nor_regions_it_shows_a_grid_and_asks_for_nothing() {
        show(MapContent())
        centerOn(valley)
        waitForMap("grid", MIN_COLORS)
        assertEquals(emptyList(), LocalOnly.refused)
    }

    @Test
    fun it_says_which_animal_was_touched() {
        val luna = marker("Luna", Freshness.LIVE, bearingDeg = 0.0, distanceM = 300.0).copy(uncertaintyM = 60.0)
        val together =
            listOf(
                "Kira",
                "Thor",
            ).map { marker(it, Freshness.DELAYED, bearingDeg = 100.0, distanceM = 350.0) }
        val alone =
            listOf(
                marker("Nala", Freshness.STALE, bearingDeg = 230.0, distanceM = 400.0),
                marker("Bimba", Freshness.LOST, bearingDeg = 300.0, distanceM = 450.0),
                marker("Laika", Freshness.LIVE, bearingDeg = 170.0, distanceM = 420.0).copy(isSelected = true),
            )
        val path = (0..10).map { Geodesy.destination(luna.position, 60.0 + 9 * it, 25.0 * it) }
        val content =
            MapContent(
                subjects = together + alone + luna,
                tracks = listOf(TrackLine(luna.color, path.reversed())),
                user = UserMarker(valley, accuracyM = 25.0, headingDeg = 45.0),
            )
        show(content)
        camera.fit(content.subjects.map { it.position })
        compose.waitUntil(TIMEOUT_MS) { camera.viewport.zoom > CITY_ZOOM }
        listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.HIGH_CONTRAST, ThemeMode.NIGHT).forEach {
            theme = it
            compose.waitForIdle()
            waitForMap(it.name.lowercase(), MANY_COLORS)
        }

        centerOn(luna.position)
        assertEquals(MapTap.OnSubject(luna.id), touchCenter())
        centerOn(together.first().position)
        assertEquals(MapTap.OnGroup(together.map { it.id }), touchCenter())
        assertEquals(0, gestures)
        compose.onNodeWithContentDescription("Map").performTouchInput { swipeUp() }
        compose.waitUntil(TIMEOUT_MS) { gestures > 0 }
        assertEquals(emptyList(), LocalOnly.refused)
    }

    private fun marker(
        name: String,
        freshness: Freshness,
        bearingDeg: Double,
        distanceM: Double,
    ) = SubjectMarker(
        id = SubjectId(name.lowercase()),
        name = name,
        iconKey = SubjectIcons.INITIAL,
        color = COLORS[name.length % COLORS.size],
        position = Geodesy.destination(valley, bearingDeg, distanceM),
        freshness = freshness,
        age = "4 min ago",
    )

    private fun centerOn(position: LatLonE7) {
        camera.centerOn(position)
        compose.waitUntil(TIMEOUT_MS) {
            val center = camera.viewport.center
            camera.viewport.zoom > CITY_ZOOM &&
                abs(center.latitude - position.latitude) < 1e-5 &&
                abs(center.longitude - position.longitude) < 1e-5
        }
    }

    private fun touchCenter(): MapTap {
        taps.clear()
        compose.onNodeWithContentDescription("Map").performTouchInput { click(center) }
        // MapLibre waits in case it is a double tap.
        compose.waitUntil(TIMEOUT_MS) { taps.isNotEmpty() }
        return taps.single()
    }

    /** Waits for the background of the theme with something on it: lines and letters have many shades. */
    private fun waitForMap(
        name: String,
        minColors: Int,
    ) = compose.waitUntil(TIMEOUT_MS) {
        val picture = screenshot(name)
        val middle = IntArray(picture.width * picture.height / 2)
        picture.getPixels(middle, 0, picture.width, 0, picture.height / 4, picture.width, picture.height / 2)
        val colors = middle.asList().groupingBy { it }.eachCount()
        colors.size > minColors && colors.maxBy { it.value }.key == background
    }

    /** `connectedDebugAndroidTest` leaves the pictures in `build/outputs`. */
    private fun screenshot(name: String): Bitmap {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bitmap = automation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        if (folder != null) {
            File(folder, "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        return bitmap
    }

    private companion object {
        const val TIMEOUT_MS = 60_000L
        const val MIN_COLORS = 8
        const val MANY_COLORS = 700
        const val CITY_ZOOM = 12
        val COLORS = listOf(Color(0xFFE07A5F), Color(0xFF3D5A80), Color(0xFFF2CC8F))
    }
}
