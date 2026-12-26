package org.pawtrace.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import kotlin.time.Duration.Companion.minutes

/** What somebody does with the app, in the demo mode, so that every phone does the same. */
internal class Journey(
    private val scope: MacrobenchmarkScope,
) {
    private val device = scope.device

    /** Without data, as after the installation, and up to the map. */
    fun startDemo() {
        device.executeShellCommand("pm clear $PACKAGE")
        PERMISSIONS.forEach { device.executeShellCommand("pm grant $PACKAGE android.permission.$it") }
        open()
        val demo = By.text(text("onboarding_demo"))
        // Below, in a small screen.
        find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(demo))
        find(demo).click()
        find(By.text(text("tab_animals")))
    }

    fun open() = scope.startActivityAndWait()

    /** Once around the map and the lists. */
    fun lookAround() {
        moveMap()
        openTab("tab_animals")
        openTab("tab_outings")
        openTab("tab_more")
        openTab("tab_map")
    }

    /** The upper half: the list is below. */
    fun moveMap() {
        val x = device.displayWidth / 2
        val y = device.displayHeight / THIRDS
        val step = device.displayWidth / 4
        device.swipe(x + step, y, x - step, y, SWIPE_STEPS)
        device.swipe(x, y - step / 2, x, y + step, SWIPE_STEPS)
        device.waitForIdle()
    }

    private fun openTab(name: String) {
        find(By.text(text(name))).click()
        device.waitForIdle()
        // Not with the list itself: the simulated animals change it, and then the one that was found is gone.
        val x = device.displayWidth / 2
        val top = device.displayHeight / THIRDS
        device.swipe(x, device.displayHeight - top, x, top, SWIPE_STEPS)
        device.waitForIdle()
    }

    private fun find(what: BySelector): UiObject2 =
        checkNotNull(device.wait(Until.findObject(what), PATIENCE)) { "There is no $what" }

    /** In the language that the app has in this phone. */
    private fun text(name: String): String {
        val app =
            InstrumentationRegistry.getInstrumentation().context.packageManager.getResourcesForApplication(
                PACKAGE,
            )
        return app.getString(app.getIdentifier(name, "string", PACKAGE))
    }

    companion object {
        const val PACKAGE = "org.pawtrace.app"
        private const val SWIPE_STEPS = 20
        private const val THIRDS = 3

        /** An emulator without the help of the processor is very slow. */
        private val PATIENCE = 2.minutes.inWholeMilliseconds
        private val PERMISSIONS = listOf("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "POST_NOTIFICATIONS")
    }
}
