package org.pawtrace.app.language

import android.os.Build
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.MainActivity
import org.pawtrace.app.PawTraceApplication
import org.pawtrace.app.R
import org.pawtrace.app.RealApplication
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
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
        runBlocking { app.language.use("es") }
        waitFor("Usar mis collares")
        runBlocking { app.language.use("") }
        waitFor("Use my collars")
    }

    /** It takes the context under the application for its own one when something wakes up the app, such as an alarm. */
    @Test
    fun `the application has its texts in that language, and the context that Android expects`() {
        val app = ApplicationProvider.getApplicationContext<PawTraceApplication>()
        runBlocking { app.language.use("es") }
        assertEquals("Animales", app.getString(R.string.tab_animals))
        assertEquals("android.app.ContextImpl", app.baseContext.javaClass.name)
    }

    private companion object {
        val PATIENCE = 10.seconds.inWholeMilliseconds
    }
}
