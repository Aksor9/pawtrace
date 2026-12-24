package org.pawtrace.app

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertTrue

/** From the first start to a map with animals that move (S3-T06). It needs an app without data. */
@RunWith(AndroidJUnit4::class)
class DemoTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** The texts of what matches, such as the row of an animal. */
    private fun texts(matcher: SemanticsMatcher): List<String> =
        compose
            .onAllNodes(matcher)
            .fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }

    private fun waitFor(
        what: String,
        condition: () -> Boolean,
    ) = compose.waitUntil(what, TIMEOUT_MS, condition)

    private fun takePicture(name: String) {
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        file.outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun aNewUserSeesAnimalsMoving() {
        waitFor(
            "the welcome screen",
        ) { compose.onAllNodesWithText("Try the demo mode").fetchSemanticsNodes().isNotEmpty() }
        takePicture("welcome")
        compose.onNodeWithText("Try the demo mode").performScrollTo().performClick()

        waitFor("the animals") { ANIMALS.any { name -> texts(hasText(name)).isNotEmpty() } }
        compose.onNodeWithText("Simulated data").assertIsDisplayed()
        compose.onNodeWithText("Connected").assertIsDisplayed()
        // The list stays closed until the user opens it.
        compose.onNodeWithText("Nearest").assertDoesNotExist()

        // The list shows the distance to each animal, and both the animal and the user walk.
        val name = ANIMALS.first { texts(hasText(it)).isNotEmpty() }
        compose.onAllNodesWithText(name).onFirst().performClick()
        val distances = mutableSetOf<String>()
        waitFor("$name to move") {
            distances += texts(hasText(name)).filter(DISTANCE::matches)
            distances.size > 2
        }
        takePicture("demo")
        assertTrue(texts(hasText(name)).any { it.endsWith(" ago") }, "A position always has its age")

        compose.onNodeWithText("Connected").performClick()
        compose.onNodeWithText("Gateways").assertIsDisplayed()
        compose.onNodeWithText("Simulated data").assertIsDisplayed()
        takePicture("gateways")
        compose.onNode(hasText("Map") and isSelectable()).performClick()
        waitFor("the map again") { texts(hasText(name)).any(DISTANCE::matches) }

        compose.onNodeWithText("Leave the demo").performClick()
        waitFor("the welcome screen again") {
            compose.onAllNodesWithText("Try the demo mode").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Try the demo mode").performScrollTo().assertIsEnabled()
    }

    private companion object {
        /** An emulator without a graphics card is slow, and a collar speaks every fifteen seconds. */
        const val TIMEOUT_MS = 120_000L
        val ANIMALS = listOf("Luna", "Kira", "Thor")
        val DISTANCE = Regex("""[\d.,]+ k?m""")
    }
}
