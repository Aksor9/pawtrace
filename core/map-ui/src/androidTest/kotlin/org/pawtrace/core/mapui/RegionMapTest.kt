package org.pawtrace.core.mapui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.rememberOpenMaps
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import java.io.File
import kotlin.test.assertEquals

/** The offline maps of the phone, without any network (RF-OFF-03, RF-OFF-07). */
@RunWith(AndroidJUnit4::class)
class RegionMapTest {
    @get:Rule(order = 0)
    val airplaneMode = AirplaneMode()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val camera = MapCameraState()
    private val base =
        region("aneto", MapLook(MapSourceKind.VECTOR, "© OpenStreetMap", MapLook.PROTOMAPS_V4), maxZoom = 14)
    private val relief = region("aneto-relief", MapLook(MapSourceKind.ELEVATION, "© Mapterhorn"), maxZoom = 12)
    private var regions by mutableStateOf(listOf(base))
    private var theme by mutableStateOf(ThemeMode.LIGHT)
    private lateinit var colors: MapColors

    @Test
    fun the_ground_the_paths_and_the_relief_are_drawn_without_network() {
        compose.setContent {
            PawTraceTheme(theme) {
                colors = MapColors.current
                OfflineMap(camera, "Map", Modifier.fillMaxSize(), maps = rememberOpenMaps(camera, regions))
            }
        }
        camera.centerOn(LatLonE7.ofDegrees(42.6315, 0.6555))

        THEMES.forEach {
            theme = it
            compose.waitForIdle()
            val ground = with(colors.map.ground) { listOf(rock, ice) }
            val details = with(colors.map) { listOf(lines.path, labels.ink) }
            waitForMap("region_${it.name.lowercase()}") { pixels ->
                ground.all { pixels.shareOf(it) > GROUND_SHARE } && details.all { pixels.shareOf(it) > DETAIL_SHARE }
            }
        }

        // The light and the shade of the relief change all the colours of the ground.
        regions = listOf(base, relief)
        waitForMap("region_relief") { pixels ->
            pixels.size > MANY_COLORS && pixels.shareOf(colors.map.ground.rock) < GROUND_SHARE
        }
        assertEquals(emptyList(), LocalOnly.refused)
    }

    private fun region(
        name: String,
        look: MapLook,
        maxZoom: Int,
    ): OfflineRegion {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.filesDir, "$name.pmtiles")
        instrumentation.context.assets
            .open(file.name)
            .use { from -> file.outputStream().use(from::copyTo) }
        return OfflineRegion(
            id = RegionId(name),
            sourceId = MapSourceId(name),
            look = look,
            name = name,
            bounds = BoundingBox(LatLonE7.ofDegrees(42.625, 0.645), LatLonE7.ofDegrees(42.64, 0.665)),
            minZoom = 10,
            maxZoom = maxZoom,
            status = RegionStatus.COMPLETED,
            filePath = file.path,
        )
    }

    /** How many pixels there are of each colour. */
    private class Pixels(
        bitmap: Bitmap,
    ) {
        private val total = bitmap.width * bitmap.height
        private val counts =
            IntArray(total)
                .also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
                .asList()
                .groupingBy { it }
                .eachCount()

        val size = counts.size

        fun shareOf(color: Color): Double = (counts[color.toArgb()] ?: 0).toDouble() / total
    }

    private fun waitForMap(
        name: String,
        isRight: (Pixels) -> Boolean,
    ) = compose.waitUntil("$name is drawn", TIMEOUT_MS) { isRight(Pixels(screenshot(name))) }

    private companion object {
        val THEMES = listOf(ThemeMode.NIGHT, ThemeMode.HIGH_CONTRAST, ThemeMode.DARK, ThemeMode.LIGHT)
        const val TIMEOUT_MS = 90_000L
        const val GROUND_SHARE = 0.05
        const val DETAIL_SHARE = 0.0005
        const val MANY_COLORS = 2_000
    }
}
