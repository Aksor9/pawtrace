package org.pawtrace.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.settings.ThemeMode
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class PawTraceThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `each mode has its own background`() {
        val backgrounds = mutableMapOf<ThemeMode, Color>()
        compose.setContent {
            ThemeMode.entries.forEach { PawTraceTheme(it) { backgrounds[it] = MaterialTheme.colorScheme.background } }
        }
        compose.runOnIdle {
            assertEquals(
                mapOf(
                    ThemeMode.SYSTEM to Palette.Light.background,
                    ThemeMode.LIGHT to Palette.Light.background,
                    ThemeMode.DARK to Palette.Dark.background,
                    ThemeMode.HIGH_CONTRAST to Palette.HighContrast.background,
                    ThemeMode.NIGHT to Palette.Night.background,
                ),
                backgrounds,
            )
        }
    }

    @Test
    @Config(qualifiers = "night")
    fun `by default it follows the system`() {
        var background = Color.Unspecified
        compose.setContent { PawTraceTheme { background = MaterialTheme.colorScheme.background } }
        compose.runOnIdle { assertEquals(Palette.Dark.background, background) }
    }

    @Test
    fun `an animal keeps its colour except at night`() {
        val colors = mutableMapOf<ThemeMode, Color>()
        compose.setContent {
            listOf(ThemeMode.LIGHT, ThemeMode.NIGHT).forEach {
                PawTraceTheme(it) { colors[it] = PawTraceTheme.subjectColor(Color.Blue) }
            }
        }
        compose.runOnIdle {
            assertEquals(mapOf(ThemeMode.LIGHT to Color.Blue, ThemeMode.NIGHT to Palette.Night.primary), colors)
        }
    }

    @Test
    fun `surfaces have a border only in high contrast`() {
        val borders = mutableMapOf<ThemeMode, Dp>()
        compose.setContent {
            ThemeMode.entries.forEach { PawTraceTheme(it) { borders[it] = PawTraceTheme.borders.surface } }
        }
        compose.runOnIdle { assertEquals(setOf(ThemeMode.HIGH_CONTRAST), borders.filterValues { it.value > 0 }.keys) }
    }
}
