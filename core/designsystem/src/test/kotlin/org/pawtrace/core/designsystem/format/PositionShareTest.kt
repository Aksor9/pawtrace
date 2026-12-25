package org.pawtrace.core.designsystem.format

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class PositionShareTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val start = Instant.parse("2026-03-14T09:05:00Z")
    private val fix =
        PositionFix(NodeNum(0xBEEF), LatLonE7.ofDegrees(42.601_234, -0.501_234), start, start, PositionSource.RADIO)

    @Test
    fun `it says who, when and where in the ways that a rescue team asks for`() {
        // Android writes a narrow space before "AM".
        val lines = app.positionText("Luna & Kira", fix).replace('\u202F', ' ').lines()
        assertEquals("Luna & Kira was here on March 14, 2026 at 9:05 AM.", lines.first())
        assertEquals(
            listOf(
                "42.601234, -0.501234",
                "UTM 30T 704987 4719560",
                "geo:42.601234,-0.501234?q=42.601234,-0.501234(Luna%20%26%20Kira)",
            ),
            lines.drop(1),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `it warns that the time is not exact`() {
        val text = app.positionText("Luna", fix.copy(timeApproximate = true))
        assertContains(text, "Luna estaba aquí")
        assertContains(text, "El collar no dijo cuándo")
    }

    @Test
    fun `the user chooses the app`() {
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        activity.sharePosition("Luna", fix)
        val chooser = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val message = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(app.positionText("Luna", fix), message?.getStringExtra(Intent.EXTRA_TEXT))
    }
}
