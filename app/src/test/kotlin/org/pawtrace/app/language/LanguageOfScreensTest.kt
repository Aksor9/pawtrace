package org.pawtrace.app.language

import android.os.Build
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.MainActivity
import org.pawtrace.app.PawTraceApplication
import org.pawtrace.app.RealApplication
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** The real app on a phone where the app itself changes the language. */
@RunWith(AndroidJUnit4::class)
@Config(application = PawTraceApplication::class, sdk = [Build.VERSION_CODES.R])
class LanguageOfScreensTest {
    @get:Rule(order = 0)
    val application = RealApplication()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) =
        compose.waitUntil(PATIENCE) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun `the screen starts again in another language`() {
        val app = ApplicationProvider.getApplicationContext<PawTraceApplication>()
        waitFor("Use my collars")
        app.language.use("es")
        waitFor("Usar mis collares")
        app.language.use("")
        waitFor("Use my collars")
    }

    private companion object {
        val PATIENCE = 10.seconds.inWholeMilliseconds
    }
}
