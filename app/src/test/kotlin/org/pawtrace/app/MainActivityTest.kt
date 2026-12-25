package org.pawtrace.app

import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** The app with its real dependency graph, as far as the map, which needs a phone. */
@RunWith(AndroidJUnit4::class)
@Config(application = PawTraceApplication::class)
class MainActivityTest {
    @get:Rule(order = 0)
    val application = RealApplication()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) =
        compose.waitUntil(PATIENCE) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun `whoever has collars says what for and connects their node first`() {
        waitFor("Use my collars")
        compose.onNodeWithText("Use my collars").performScrollTo().performClick()
        waitFor("Decide later")
        compose.onNodeWithText("Decide later").performClick()
        waitFor("Connect your node")
        // On a busy computer, the title comes before the rest has its place.
        listOf("Search by Bluetooth", "Do it later").forEach { text ->
            compose.waitUntil(PATIENCE) { compose.onNodeWithText(text).isDisplayed() }
        }
    }

    @Test
    fun `the system clock moves forward`() {
        val clock = SystemClock()
        assertTrue(clock.now() <= clock.now())
    }

    private companion object {
        val PATIENCE = 10.seconds.inWholeMilliseconds
    }
}
