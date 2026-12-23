package org.pawtrace.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class PawTraceThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the dark theme has a darker background than the light one`() {
        var light = 0f
        var dark = 0f
        compose.setContent {
            PawTraceTheme(darkTheme = false) { light = MaterialTheme.colorScheme.background.luminance() }
            PawTraceTheme(darkTheme = true) { dark = MaterialTheme.colorScheme.background.luminance() }
        }
        compose.runOnIdle { assertTrue(dark < light) }
    }
}
