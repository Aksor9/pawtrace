package org.pawtrace.feature.offlinemaps

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.megabytes
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.MapSpace
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.feature.offlinemaps.list.OfflineMapsRoute
import org.pawtrace.feature.offlinemaps.list.OfflineMapsUiEvent
import org.pawtrace.feature.offlinemaps.list.OfflineMapsViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import org.pawtrace.core.designsystem.R as DesignR

/** The list of maps. The screen is narrow because Robolectric places a text field in a dialog out of a wider one. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h1200dp")
class OfflineMapsTest {
    @get:Rule
    val compose = createComposeRule()

    private var world = MapWorld()
    private lateinit var viewModel: OfflineMapsViewModel

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = world.context.getString(id, *arguments)

    private fun open() {
        viewModel = world.list()
        compose.setContent { PawTraceTheme { OfflineMapsRoute({}, {}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun clickInDialog(
        @StringRes id: Int,
    ) {
        compose.onNode(hasText(text(id)) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onNodeWithText(text, substring = true).assertExists()

    @Test
    fun `without maps it says what they are for, and imports the file that the user picks`() {
        world.importer.result = AppResult.Ok(Maps.file)
        open()
        shows(text(R.string.maps_none_text))
        viewModel.onEvent(OfflineMapsUiEvent.FilePicked("content://files/1"))
        compose.waitForIdle()
        assertEquals(listOf("content://files/1"), world.importer.addresses.toList())
        shows("Aneto")
        shows(text(R.string.maps_ready))
    }

    @Test
    fun `a file that is not a map is explained, and only one is imported at a time`() {
        world.fill(Maps.ordesa)
        val turn = CompletableDeferred<Unit>()
        world.importer.work = { progress ->
            progress(DownloadProgress(1, 4))
            turn.await()
        }
        world.importer.result = AppResult.Err(AppError.MapFileUnsupported)
        open()
        viewModel.onEvent(OfflineMapsUiEvent.FilePicked("content://files/film"))
        compose.waitForIdle()
        shows(text(R.string.maps_importing))
        compose.onNodeWithText(text(R.string.maps_import)).assertIsNotEnabled()
        turn.complete(Unit)
        compose.waitForIdle()
        shows(text(AppError.MapFileUnsupported.message))
        click(text(DesignR.string.action_dismiss))
        compose.onNodeWithText(text(AppError.MapFileUnsupported.message)).assertDoesNotExist()
        shows("Ordesa")
    }

    @Test
    fun `a download can be paused, continued and stopped`() {
        world.fill(Maps.ordesa.copy(status = RegionStatus.QUEUED, filePath = null, sizeBytes = 0, version = null))
        open()
        shows(text(R.string.maps_queued))
        click(text(R.string.maps_pause))
        shows(text(R.string.maps_paused))
        click(text(R.string.maps_resume))
        assertEquals(true, world.queue.waiting[Maps.ordesa.id])
        click(text(R.string.maps_cancel))
        clickInDialog(R.string.maps_cancel_dismiss)
        assertEquals(1, world.stored().size)
        click(text(R.string.maps_cancel))
        clickInDialog(R.string.maps_cancel_confirm)
        assertEquals(emptyList(), world.stored())
        shows(text(R.string.maps_none))
    }

    @Test
    fun `it says how much is here while it downloads`() {
        world.fill(Maps.ordesa.copy(status = RegionStatus.QUEUED, filePath = null))
        world.downloader.downloads +=
            { progress ->
                progress(DownloadProgress(457, 1_000))
                awaitCancellation()
            }
        open()
        val work = CoroutineScope(Dispatchers.Main).launch { world.download.run(Maps.ordesa.id) }
        compose.waitForIdle()
        shows(text(R.string.maps_downloading_percent, 45))
        work.cancel()
    }

    @Test
    fun `the maps that are coming go first, with their buttons always in the same place`() {
        val coming = Maps.ordesa.copy(id = RegionId("posets"), name = "Posets", filePath = null)
        world.fill(Maps.ordesa, coming.copy(status = RegionStatus.VERIFYING))
        open()
        assertEquals(
            listOf("Posets", "Ordesa"),
            viewModel.state.value.maps
                ?.map { it.region.name },
        )
        compose.onNodeWithText(text(R.string.maps_pause)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.maps_cancel)).assertIsEnabled()
    }

    @Test
    fun `what failed says why`() {
        val failed = Maps.ordesa.copy(status = RegionStatus.FATAL_ERROR, errorCode = AppError.MapNoSpace.code)
        world.fill(failed.copy(filePath = null))
        open()
        shows(text(AppError.MapNoSpace.message))
        click(text(R.string.maps_retry))
        assertEquals(RegionStatus.QUEUED, world.stored().single().status)
    }

    @Test
    fun `the update of a map can be stopped without losing it`() {
        world.fill(Maps.ordesa.copy(status = RegionStatus.OUTDATED))
        open()
        click(text(R.string.maps_update))
        assertEquals(RegionStatus.QUEUED, world.stored().single().status)
        click(text(R.string.maps_cancel))
        assertEquals(Maps.ordesa.copy(status = RegionStatus.OUTDATED), world.stored().single())
    }

    @Test
    fun `a map can be renamed and deleted`() {
        world.fill(Maps.ordesa)
        open()
        click(text(R.string.maps_rename))
        compose.onNode(hasSetTextAction()).performTextReplacement(" ")
        compose.onNode(hasText(text(R.string.maps_save))).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("Pyrenees")
        clickInDialog(R.string.maps_save)
        shows("Pyrenees")
        click(text(R.string.maps_delete))
        clickInDialog(R.string.maps_delete)
        assertEquals(emptyList(), world.stored())
    }

    @Test
    fun `the user can say that the images of a file are heights`() {
        world.fill(Maps.imported)
        open()
        click(text(R.string.maps_is_relief))
        assertEquals(
            MapSourceKind.ELEVATION,
            world
                .stored()
                .single()
                .look.kind,
        )
        click(text(R.string.maps_is_image))
        assertEquals(Maps.imported, world.stored().single())
    }

    @Test
    fun `it shows the room that the maps take`() {
        world.fill(Maps.ordesa)
        world.downloader.space = MapSpace(usedBytes = 48_000_000, freeBytes = 9_000_000_000)
        open()
        val sizes = listOf(48_000_000, 4_096.megabytes, 9_000_000_000).map(::size)
        shows(text(R.string.maps_storage, sizes[0], sizes[1]))
        shows(text(R.string.maps_storage_free, sizes[2]))
    }

    @Test
    fun `only a wrong catalogue is worth a message when it opens`() {
        val invalid = AppResult.Err(AppError.MapCatalogueInvalid)
        world = MapWorld(InMemoryMapSourceRegistry(listOf(Maps.base), invalid))
        open()
        compose.onNodeWithText(text(AppError.MapCatalogueInvalid.message)).assertIsDisplayed()
    }

    private fun size(bytes: Long) = Formatter.formatShortFileSize(world.context, bytes)
}
