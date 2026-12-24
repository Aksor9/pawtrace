package org.pawtrace.core.mapui

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.test.assertTrue

/** What is on the screen. `connectedDebugAndroidTest` leaves the pictures in `build/outputs`. */
internal fun screenshot(name: String): Bitmap {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val bitmap = automation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
    if (folder != null) {
        File(folder, "$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
    return bitmap
}
