package org.pawtrace.core.designsystem.chart

import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.core.graphics.createBitmap

/** The tests do not draw unless someone needs a picture. */
internal fun <A : ComponentActivity> AndroidComposeTestRule<*, A>.drawOnce() =
    runOnIdle {
        val view = activity.window.decorView
        view.draw(Canvas(createBitmap(view.width, view.height)))
    }
