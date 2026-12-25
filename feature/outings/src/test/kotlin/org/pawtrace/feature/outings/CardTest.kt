package org.pawtrace.feature.outings

import android.app.Application
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryBinaryFiles
import org.pawtrace.feature.outings.card.CardProgress
import org.pawtrace.feature.outings.card.CardScreen
import org.pawtrace.feature.outings.card.CardUiEffect
import org.pawtrace.feature.outings.card.CardUiEvent
import org.pawtrace.feature.outings.card.CardUiState
import org.pawtrace.feature.outings.card.CardViewModel
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/** The image to show an outing to others (RF-EST-11). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private val files = InMemoryBinaryFiles()
    private val ordesa = Outing(OutingId("ordesa"), "Ordesa", Samples.START, subjects = setOf(bench.nala.id))
    private val sent = mutableListOf<String>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val viewModel by lazy {
        val dispatchers = TestDispatcherProvider(UnconfinedTestDispatcher())
        with(bench) { CardViewModel(ordesa.id.value, journal, maps, files, settings, dispatchers) }
    }
    private val effects = mutableListOf<CardUiEffect>()

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    private fun open() {
        runBlocking { bench.outings.start(ordesa) }
        bench.hearNala(times = 31, ordesa.id, stepM = 40.0, climbM = 2)
        bench.walk(times = 31, ordesa.id)
        runBlocking { bench.outings.finish(ordesa.id, Samples.START + 1.hours) }
        bench.compute()
        compose.setContent {
            // Without the map, which needs its native code.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                PawTraceTheme {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(viewModel) { viewModel.effects.collect { effects += it } }
                    CardScreen(state, viewModel::onEvent, onSend = { sent += it }, onBack = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private fun click(
        @StringRes id: Int,
    ) {
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun saveTo(address: String) {
        click(R.string.card_save)
        compose.waitUntil { effects.isNotEmpty() }
        assertEquals(listOf<CardUiEffect>(CardUiEffect.AskForFile("Ordesa", Samples.START)), effects)
        effects.clear()
        viewModel.onEvent(CardUiEvent.FileChosen(address))
        compose.waitForIdle()
    }

    @Test
    fun `the image has the figures of everybody, and the place only if the user wants`() {
        open()
        compose
            .onNodeWithContentDescription(text(R.string.route_map, "Nala, ${text(R.string.summary_you)}"))
            .assertIsDisplayed()
        compose.onNode(hasText("Nala") and hasText("1.2 km") and hasText("60\u00A0m", substring = true)).assertExists()
        compose.onNode(hasText(text(R.string.summary_you)) and hasText("2.4 km")).assertExists()
        sees(text(R.string.card_place_hidden))
        click(R.string.card_place)
        sees(text(R.string.card_place_shown))
    }

    @Test
    fun `the image goes to the file that the user chooses, and from there to other apps`() {
        open()
        saveTo("content://card.png")
        sees(text(R.string.card_saved))
        val image = assertIs<ByteArray>(files.files["content://card.png"])
        val picture = BitmapFactory.decodeByteArray(image, 0, image.size)
        assertTrue(picture.width > 200 && picture.height > 200, "${picture.width} x ${picture.height}")
        val colors = (0 until picture.width).flatMap { x -> (0 until picture.height).map { picture.getPixel(x, it) } }
        // The route of Nala is there, over a light background.
        assertTrue(
            colors.count {
                it ==
                    bench.nala.color.value
                        .toInt()
            } > 100,
        )
        assertTrue(colors.count { Color.luminance(it) > 0.8f } > colors.size / 2)

        click(R.string.card_send)
        assertEquals(listOf("content://card.png"), sent)
        // Another one is not saved yet.
        click(R.string.card_place)
        compose.onNodeWithText(text(R.string.card_send)).assertDoesNotExist()
    }

    @Test
    fun `if the file fails or the app was closed, the user can do it again`() {
        open()
        saveTo("")
        sees(text(AppError.NotFound("file").message))
        // Android opens the app again with the file, but the image is lost.
        viewModel.onEvent(CardUiEvent.FileChosen("content://card.png"))
        compose.waitForIdle()
        sees(text(R.string.card_interrupted))
        assertEquals(emptyMap(), files.files)
        assertEquals(CardProgress.Interrupted, assertIs<CardUiState.Content>(viewModel.state.value).progress)
    }

    @Test
    fun `it closes if the outing does not exist any more`() {
        open()
        runBlocking { bench.outings.delete(ordesa.id) }
        compose.waitForIdle()
        assertEquals(listOf<CardUiEffect>(CardUiEffect.Close), effects)
    }
}
