package org.pawtrace.core.location

import android.app.Application
import android.content.Intent
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class PhoneBatterySaverTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val power = shadowOf(app.getSystemService(PowerManager::class.java))

    @Test
    fun `it says when the battery saver changes`() =
        runTest {
            PhoneBatterySaver(app).isOn.test {
                assertFalse(awaitItem())
                power.setIsPowerSaveMode(true)
                app.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
                shadowOf(app.mainLooper).idle()
                assertTrue(awaitItem())
            }
        }
}
