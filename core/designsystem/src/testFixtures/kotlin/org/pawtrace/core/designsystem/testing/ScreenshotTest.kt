package org.pawtrace.core.designsystem.testing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.ThemeMode
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compares a component with its reference image: the four themes together, once in English and once in
 * Spanish with the font at 200 %, which is the longest text that a screen has to bear.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w720dp-h2400dp-hdpi")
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
    }

    @Before
    fun configure() {
        RuntimeEnvironment.setQualifiers("+${variant.language}")
        RuntimeEnvironment.setFontScale(variant.fontScale)
    }

    protected fun capture(
        name: String,
        content: @Composable () -> Unit,
    ) = captureRoboImage("src/test/screenshots/$name${variant.suffix}.png") {
        Column {
            THEMES.forEach { pair ->
                Row {
                    pair.forEach { mode ->
                        PawTraceTheme(mode) { Surface(Modifier.width(360.dp), content = content) }
                    }
                }
            }
        }
    }

    companion object {
        private val THEMES =
            listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.HIGH_CONTRAST, ThemeMode.NIGHT).chunked(2)

        @JvmStatic
        @Parameters(name = "{0}")
        fun variants(): List<Array<Variant>> = Variant.entries.map { arrayOf(it) }
    }
}
