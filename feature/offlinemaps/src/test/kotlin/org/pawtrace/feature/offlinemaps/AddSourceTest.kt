package org.pawtrace.feature.offlinemaps

import androidx.annotation.StringRes
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.TileFormat
import org.pawtrace.feature.offlinemaps.source.AddSourceRoute
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** A source of the user (SDD §12.3). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h1600dp")
class AddSourceTest {
    @get:Rule
    val compose = createComposeRule()

    private val world = MapWorld()
    private var closed = 0

    private fun text(
        @StringRes id: Int,
    ) = world.context.getString(id)

    private fun open(saved: SavedStateHandle = SavedStateHandle()) {
        val viewModel = world.newSource(saved)
        compose.setContent { PawTraceTheme { AddSourceRoute({ closed++ }, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun write(
        @StringRes label: Int,
        content: String,
    ) = compose.onNode(hasSetTextAction() and hasText(text(label))).performTextInput(content)

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun save() {
        compose.onNodeWithText(text(R.string.source_add)).performClick()
        compose.waitForIdle()
    }

    private fun own() =
        runBlocking {
            val ids = world.registry.own.first()
            world.registry.sources
                .first()
                .filter { it.id in ids }
        }

    @Test
    fun `a server of tiles`() {
        open()
        write(R.string.maps_name, "Topographic")
        write(R.string.source_address, "https://tiles.example.org/{z}/{x}/{y}?key={key}")
        compose.onNodeWithText(text(R.string.maps_kind_vector)).assertDoesNotExist()
        click(TileFormat.JPEG.name)
        write(R.string.source_attribution, "© Mapping agency")
        click(text(R.string.source_terms))
        save()
        val source = own().single()
        assertEquals(DownloadStrategy.XYZ_TILES to TileFormat.JPEG, source.strategy to source.tiles?.format)
        assertEquals(MapSourceKind.RASTER to true, source.kind to source.policy.requiresApiKey)
        assertEquals(1, closed)
    }

    @Test
    fun `it says what is missing, and until when`() {
        open()
        compose.onNodeWithText(text(R.string.source_name_missing)).assertDoesNotExist()
        save()
        compose.onNodeWithText(text(R.string.source_name_missing)).assertExists()
        compose.onNodeWithText(text(R.string.source_address_wrong)).assertExists()
        compose.onNodeWithText(text(R.string.source_terms_missing)).assertExists()
        write(R.string.maps_name, "Topographic")
        compose.onNodeWithText(text(R.string.source_name_missing)).assertDoesNotExist()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.source_terms_missing)).assertDoesNotExist()
        assertEquals(emptyList(), own())
        assertEquals(0, closed)
    }

    @Test
    fun `what is written survives the death of the app`() {
        val saved = SavedStateHandle()
        open(saved)
        write(R.string.maps_name, "Topographic")
        compose.waitForIdle()
        assertEquals(
            "Topographic",
            world
                .newSource(saved)
                .state.value.draft
                ?.name,
        )
    }
}
