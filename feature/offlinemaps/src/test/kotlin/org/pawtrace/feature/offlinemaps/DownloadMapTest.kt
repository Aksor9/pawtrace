package org.pawtrace.feature.offlinemaps

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.common.megabytes
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.map.MapSizes
import org.pawtrace.core.domain.map.MapSpace
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.feature.offlinemaps.download.DownloadMapRoute
import org.pawtrace.feature.offlinemaps.download.DownloadMapUiEvent
import org.pawtrace.feature.offlinemaps.download.DownloadMapViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

/** The choice of a map: its size, the limits and the sources (RF-OFF-02). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h1400dp")
class DownloadMapTest {
    @get:Rule
    val compose = createComposeRule()

    private var world = MapWorld()
    private lateinit var viewModel: DownloadMapViewModel
    private var closed = 0

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = world.context.getString(id, *arguments)

    private fun size(bytes: Long) = Formatter.formatShortFileSize(world.context, bytes)

    private fun open(saved: SavedStateHandle = SavedStateHandle()) {
        viewModel = world.choice(saved)
        compose.setContent {
            PawTraceTheme {
                // Without MapLibre, which needs a real phone.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    DownloadMapRoute({ closed++ }, {}, viewModel = viewModel)
                }
            }
        }
        compose.waitForIdle()
    }

    /** With an area, as if the user had chosen it on the map. */
    private fun openDetails() {
        open()
        viewModel.onEvent(DownloadMapUiEvent.AreaChosen(Maps.ordesa.bounds, "Map 1"))
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun clickButton(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = click(text(id, *arguments))

    private fun shows(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = compose.onNodeWithText(text(id, *arguments), substring = true).assertExists()

    private val startButton get() = compose.onNodeWithText(text(R.string.download_start))

    @Test
    fun `the size is known before the download, and changes with the detail`() {
        world.sizesFrom(3_000)
        openDetails()
        val zoom = Defaults.MAPS_DEFAULT_MAX_ZOOM.default
        shows(R.string.download_size, size(3_000L shl zoom))
        shows(R.string.download_level_paths)
        viewModel.onEvent(DownloadMapUiEvent.ZoomChosen(10))
        compose.waitForIdle()
        shows(R.string.download_size, size(3_000L shl 10))
        shows(R.string.download_level_villages)

        compose.onNode(hasSetTextAction()).performTextReplacement(" ")
        startButton.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("Ordesa")
        startButton.assertIsEnabled().performClick()
        compose.waitForIdle()
        val stored = world.stored().single()
        assertEquals(listOf("Ordesa", 10, Maps.ordesa.bounds), listOf(stored.name, stored.maxZoom, stored.bounds))
        assertEquals(true, world.queue.waiting[stored.id])
        assertEquals(1, closed)
    }

    @Test
    fun `the relief is one more map, with its own size`() {
        world.sizesFrom(3_000)
        openDetails()
        compose.onNode(hasText("Mountain relief") and isToggleable()).assertIsOff().performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Mountain relief") and isToggleable()).assertIsOn()
        shows(R.string.download_size, size((3_000L shl 14) + (3_000L shl 12)))
        startButton.performClick()
        compose.waitForIdle()
        assertEquals(
            setOf(Maps.base.id to 14, Maps.relief.id to 12),
            world.stored().map { it.sourceId to it.maxZoom }.toSet(),
        )
    }

    @Test
    fun `over the limit of the source, it proposes the detail that fits`() {
        // 2 GB are the most that this source allows: 1.6 GB fit, and 3.2 GB do not.
        world.sizesFrom(200_000)
        openDetails()
        shows(AppError.MapAreaTooBig.message)
        startButton.assertIsNotEnabled()
        clickButton(R.string.download_lower, 13)
        shows(R.string.download_size, size(200_000L shl 13))
        startButton.assertIsEnabled()
        assertEquals(emptyList(), world.stored())
    }

    @Test
    fun `without space in the phone, it proposes less detail`() {
        world.sizesFrom(100_000)
        world.downloader.space = MapSpace(usedBytes = 0, freeBytes = 1_000.megabytes)
        openDetails()
        shows(AppError.MapNoSpace.message)
        // 500 MB are the margin that the app always leaves.
        clickButton(R.string.download_lower, 12)
        startButton.assertIsEnabled()
    }

    @Test
    fun `without room for any useful map, only another area can help`() {
        world.sizesFrom(3_000_000)
        runBlocking { world.settings.set(Defaults.MAPS_MAX_STORAGE_MB, 256) }
        openDetails()
        shows(AppError.MapStorageFull.message)
        startButton.assertIsNotEnabled()
        clickButton(R.string.download_other_area)
        assertNull(viewModel.state.value.details)
    }

    @Test
    fun `an estimate says that it is not exact`() {
        world.downloader.estimate = { AppResult.Ok(MapSizes(mapOf(14 to 7_000_000), isExact = false)) }
        openDetails()
        shows(R.string.download_size_about, size(7_000_000))
    }

    @Test
    fun `without network it can be measured again`() {
        val error = AppError.MapDownloadInterrupted
        world.downloader.estimate = { AppResult.Err(error) }
        openDetails()
        shows(error.message)
        startButton.assertIsNotEnabled()
        world.sizesFrom(3_000)
        clickButton(error.suggestedAction.label)
        shows(R.string.download_size, size(3_000L shl 14))
    }

    @Test
    fun `without any source there is nothing to download`() {
        openDetails()
        compose.onNode(hasText("OpenStreetMap", substring = true) and isToggleable()).performClick()
        compose.waitForIdle()
        shows(R.string.download_nothing_chosen)
        startButton.assertIsNotEnabled()
    }

    @Test
    fun `a source with a key asks for it, and keeps it encrypted`() {
        world = MapWorld(InMemoryMapSourceRegistry(listOf(Maps.base, Maps.paid)))
        openDetails()
        compose.onNode(hasText("Hiking maps") and isToggleable()).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput(" abc123 ")
        clickButton(R.string.maps_save)
        val name = MapKeys.nameOf(Maps.paid.id)
        assertEquals("abc123", runBlocking { world.secrets.read(name) }.getOrNull()?.revealText())
        compose.onNode(hasText("Hiking maps") and isToggleable()).assertIsOn()
        shows(R.string.download_key_change)
        shows(R.string.download_size, "")
    }

    @Test
    fun `a source that does not allow downloads can not be chosen`() {
        val closed = Maps.paid.copy(policy = Maps.base.policy.copy(offlineAllowed = false))
        world = MapWorld(InMemoryMapSourceRegistry(listOf(Maps.base, closed)))
        openDetails()
        compose.onNode(hasText("Hiking maps") and isToggleable()).assertIsNotEnabled()
        shows(R.string.download_not_allowed)
    }

    @Test
    fun `the user can remove only their own sources`() {
        val own = Maps.relief.copy(id = MapSourceId("own"), names = mapOf("en" to "My relief"))
        runBlocking { world.registry.add(own, areTermsAccepted = true) }
        openDetails()
        click(text(R.string.download_source_remove))
        val confirm = hasText(text(R.string.download_source_remove)) and hasAnyAncestor(isDialog())
        compose.onNode(confirm).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("My relief").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.download_source_remove)).assertDoesNotExist()
    }

    @Test
    fun `without a map of the world, it is offered with its size`() {
        world.sizesFrom(1_000_000)
        open()
        clickButton(R.string.download_world, size(64_000_000))
        val stored = world.stored().single()
        assertEquals(BoundingBox.WORLD to Defaults.MAPS_OVERVIEW_ZOOM.default, stored.bounds to stored.maxZoom)
        shows(R.string.download_world_coming)
        world.fill(stored.copy(filePath = "/maps/world.pmtiles", status = Maps.ordesa.status))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.download_world_coming)).assertDoesNotExist()
    }

    @Test
    fun `without network, the user can go on without a map of the world`() {
        world.downloader.estimate = { AppResult.Err(AppError.MapDownloadInterrupted) }
        open()
        shows(AppError.MapDownloadInterrupted.message)
        clickButton(R.string.download_world_decline)
        shows(R.string.download_area_choose)
    }

    @Test
    fun `without space for the map of the world, the app says why and the user can go on`() {
        world.sizesFrom(1_000_000)
        world.downloader.space = MapSpace(usedBytes = 0, freeBytes = 510.megabytes)
        open()
        shows(AppError.MapNoSpace.message)
        clickButton(R.string.download_world_decline)
        shows(R.string.download_area_choose)
    }

    @Test
    fun `the area is what the user marks on the map`() {
        open()
        clickButton(R.string.download_world_decline)
        // Without gestures, the map shows the world from very far.
        clickButton(R.string.download_shape_screen)
        clickButton(R.string.download_area_choose)
        val screen = assertNotNull(viewModel.state.value.details).area
        compose.onNodeWithContentDescription(text(DesignR.string.go_back)).performClick()
        compose.waitForIdle()
        assertNull(viewModel.state.value.details)
        clickButton(R.string.download_shape_circle)
        clickButton(R.string.download_area_choose)
        val circle = assertNotNull(viewModel.state.value.details).area
        assertTrue(circle.east - circle.west < 0.2 && screen.east - screen.west > 100, "$circle in $screen")
    }

    @Test
    fun `a corner of the area follows the finger`() {
        world.fill(Maps.ordesa.copy(bounds = BoundingBox.WORLD))
        open()

        fun mark() =
            compose.onNodeWithContentDescription(text(R.string.download_area_description, ""), substring = true)

        fun sides() = mark().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        val before = sides()
        mark().performTouchInput { swipe(percentOffset(0.88f, 0.88f), percentOffset(0.6f, 0.6f)) }
        compose.waitForIdle()
        assertNotEquals(before, sides())
    }

    @Test
    fun `the choice survives the death of the app`() {
        val saved = SavedStateHandle()
        world.choice(saved).onEvent(DownloadMapUiEvent.AreaChosen(Maps.ordesa.bounds, "Ordesa"))
        open(saved)
        compose.onNode(hasSetTextAction() and hasText("Ordesa")).assertExists()
    }
}
