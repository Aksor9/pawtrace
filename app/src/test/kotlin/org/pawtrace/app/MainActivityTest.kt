package org.pawtrace.app

import androidx.compose.ui.test.assertIsDisplayed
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
        compose.waitUntil(10.seconds.inWholeMilliseconds) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun `whoever has collars connects their node first`() {
        waitFor("Use my collars")
        compose.onNodeWithText("Use my collars").performScrollTo().performClick()
        waitFor("Connect your node")
        compose.onNodeWithText("Search by Bluetooth").assertIsDisplayed()
        compose.onNodeWithText("Do it later").assertIsDisplayed()
    }

    @Test
    fun `the system clock moves forward`() {
        val clock = SystemClock()
        assertTrue(clock.now() <= clock.now())
    }
}
