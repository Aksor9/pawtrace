package org.pawtrace.core.designsystem.testing

import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.ThemeMode
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Compares a component with its reference image: the four themes together, once in English and once in
 * Spanish with the font at 200 %, which is the longest text that a screen has to bear. Each picture has to pass
 * the [AccessibilityAudit] too, which writes what a screen reader would say in `build/screen-reader`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w720dp-h4800dp-hdpi")
abstract class ScreenshotTest(
    private val variant: Variant,
) {
    enum class Variant(
        val suffix: String,
        val fontScale: Float,
        val language: String,
    ) {
        NORMAL("", 1f, "en"),
        LARGE_FONT("-font200", 2f, "es"),

        /** Nobody speaks it: words with accents and a third longer, as those of other languages. Without a picture. */
        LONG_WORDS("-long", 1f, "en-rXA"),

        /** The other one from right to left. Without a picture either. */
        RIGHT_TO_LEFT("-rtl", 1f, "ar-rXB-ldrtl"),
        ;

        val hasPicture: Boolean get() = this == NORMAL || this == LARGE_FONT
    }

    @Before
    fun configure() {
        RuntimeEnvironment.setQualifiers("+${variant.language}")
        // Only one theme.
        if (!variant.hasPicture) RuntimeEnvironment.setQualifiers("+w360dp-h2400dp")
        RuntimeEnvironment.setFontScale(variant.fontScale)
    }

    /** @param isPreview it shows the start of long texts on purpose, and something else shows them whole. */
    protected fun capture(
        name: String,
        isPreview: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val audit = AccessibilityAudit()
        val picture = name + variant.suffix
        if (variant.hasPicture) {
            captureRoboImage("src/test/screenshots/$picture.png") {
                audit.Screen {
                    Column {
                        THEMES.forEach { pair -> Row { pair.forEach { mode -> Pane(mode, content) } } }
                    }
                }
            }
        } else {
            draw { audit.Screen { Pane(ThemeMode.LIGHT, content) } }
        }
        audit.assertClean(File("build/screen-reader/$picture.txt"), isPreview)
    }

    @Composable
    private fun Pane(
        mode: ThemeMode,
        content: @Composable () -> Unit,
    ) = PawTraceTheme(mode) {
        Surface(Modifier.width(360.dp).heightIn(max = 2400.dp), content = content)
    }

    /** On a paper that nobody keeps. */
    private fun draw(content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent(content = content)
        waitForFrames()
        val view = activity.get().window.decorView
        view.draw(Canvas(createBitmap(view.width, view.height)))
        activity.close()
        // Compose has one clock for all the tests. A frame that is left waiting would stop the next ones.
        waitForFrames()
    }

    private fun waitForFrames() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    companion object {
        private val THEMES =
            listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.HIGH_CONTRAST, ThemeMode.NIGHT).chunked(2)

        @JvmStatic
        @Parameters(name = "{0}")
        fun variants(): List<Array<Variant>> = Variant.entries.map { arrayOf(it) }
    }
}
