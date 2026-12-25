package org.pawtrace.core.mapui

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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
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
import org.pawtrace.core.mapui.content.NodeMarker
import org.pawtrace.core.mapui.content.PlaceMarker
import org.pawtrace.core.mapui.content.RouteCursor
import org.pawtrace.core.mapui.content.SubjectMarker
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.mapui.content.ZoneArea
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertIs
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

    /** The screen only goes on while the test waits for it. */
    private fun takePicture(): ImageBitmap {
        val picture = CoroutineScope(Dispatchers.Default).async { camera.takePicture() }
        compose.waitUntil(TIMEOUT_MS) { picture.isCompleted }
        return runBlocking { picture.await() }
    }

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

    /** The picture is to look at it: the gap is dashed, the names follow the ways and the cursor is over them. */
    @Test
    fun it_draws_the_routes_of_an_outing() {
        val way = (0..60).map { Geodesy.destination(valley, bearingDeg = 40.0 + 2 * it, distanceM = 15.0 * it) }
        val lines =
            listOf(
                TrackLine(Color.Gray, way.map { Geodesy.destination(it, 0.0, distanceM = 120.0) }, name = "You"),
                TrackLine(Color(0xFFC8553D), way.take(30), name = "Nala"),
                TrackLine(Color(0xFFC8553D), listOf(way[29], way[40]), isGap = true),
                TrackLine(Color(0xFFC8553D), way.drop(40), name = "Nala"),
            )
        show(MapContent(tracks = lines, cursor = RouteCursor(Color(0xFFC8553D), way[15])))
        camera.fit(way)
        compose.waitUntil(TIMEOUT_MS) { camera.viewport.zoom > CITY_ZOOM }
        waitForMap("routes", MANY_COLORS)
        val pixels = takePicture().toPixelMap()
        val route = lines[1].color.toArgb()
        val seen =
            (0 until pixels.width).sumOf { x ->
                (0 until pixels.height).count { pixels[x, it].toArgb() == route }
            }
        assertTrue(seen > MANY_COLORS, "$seen pixels of the route of Nala")
        assertEquals(emptyList(), LocalOnly.refused)
    }

    @Test
    fun the_places_are_under_the_animals_and_can_not_be_touched() {
        val corners = listOf(20.0, 60.0, 100.0).map { Geodesy.destination(valley, it, distanceM = 500.0) }
        val luna = marker("Luna", Freshness.LIVE, bearingDeg = 200.0, distanceM = 330.0)
        val content =
            MapContent(
                subjects = listOf(luna),
                zones =
                    listOf(
                        ZoneArea("Farm", Geofence.Shape.Circle(luna.position, radiusM = 150.0)),
                        ZoneArea("Orchard", Geofence.Shape.Polygon(corners)),
                    ),
                places =
                    listOf(
                        PlaceMarker("Red van", "car", Geodesy.destination(valley, 300.0, distanceM = 350.0)),
                        PlaceMarker("Under Luna", "pin", luna.position),
                    ),
                nodes =
                    listOf(
                        NodeMarker("Router", Geodesy.destination(valley, 340.0, distanceM = 200.0), "2 min ago"),
                    ),
                corners = corners,
            )
        show(content)
        camera.fit(corners + luna.position)
        compose.waitUntil(TIMEOUT_MS) { camera.viewport.zoom > CITY_ZOOM }
        waitForMap("places", MANY_COLORS)
        centerOn(luna.position)
        assertEquals(MapTap.OnSubject(luna.id), touchCenter())
        centerOn(content.places.first().position)
        val ground = assertIs<MapTap.OnGround>(touchCenter())
        assertEquals(0.0, Geodesy.distanceM(content.places.first().position, ground.position), absoluteTolerance = 10.0)
        assertEquals(emptyList(), LocalOnly.refused)
    }

    /** The map writes the age, so it is a way to give it any text (ADR-002). */
    @Test
    fun text_in_any_alphabet_does_not_leave_a_hole() {
        val texts = listOf("5 min ★ 🐕", "काठमाण्डौ ไทย", "مراكش ירושלים", "中国 カタカナ 한국", "ꓘ བོད་ ქართული")
        val markers =
            texts.mapIndexed { i, text -> marker("$i", Freshness.LIVE, 72.0 * i, distanceM = 300.0).copy(age = text) }
        show(MapContent(markers))
        camera.fit(markers.map { it.position })
        waitForMap("alphabets", MANY_COLORS)
        markers.forEach {
            centerOn(it.position)
            assertEquals(MapTap.OnSubject(it.id), touchCenter())
        }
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

    private companion object {
        const val TIMEOUT_MS = 60_000L
        const val MIN_COLORS = 8
        const val MANY_COLORS = 700
        const val CITY_ZOOM = 12
        val COLORS = listOf(Color(0xFFE07A5F), Color(0xFF3D5A80), Color(0xFFF2CC8F))
    }
}
