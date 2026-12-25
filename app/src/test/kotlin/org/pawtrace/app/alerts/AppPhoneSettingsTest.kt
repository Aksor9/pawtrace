package org.pawtrace.app.alerts

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.model.Severity
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class AppPhoneSettingsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AppPhoneSettings(Robolectric.buildActivity(ComponentActivity::class.java).get())

    private fun opened(): Intent = shadowOf(app).nextStartedActivity

    @Test
    fun `each thing opens its own settings, those of this app`() {
        phone.allowNotifications()
        with(opened()) {
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, action)
            assertEquals(app.packageName, getStringExtra(Settings.EXTRA_APP_PACKAGE))
        }
        phone.changeSound(Severity.WARNING)
        assertEquals("alerts_warning", opened().getStringExtra(Settings.EXTRA_CHANNEL_ID))
        phone.allowLockScreen()
        assertEquals("package:${app.packageName}", opened().dataString)
    }
}
