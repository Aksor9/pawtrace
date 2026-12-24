package org.pawtrace.app.tracking

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.PawTraceApplication
import org.pawtrace.app.RealApplication
import org.pawtrace.core.notifications.TrackingNotifications
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@Config(application = PawTraceApplication::class)
class MeshForegroundServiceTest {
    @get:Rule
    val application = RealApplication()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val controller = Robolectric.buildService(MeshForegroundService::class.java).create()
    private val service = controller.get()

    /** What Android does when it starts the service again: it has no intent. */
    private fun restart(): Int = service.onStartCommand(null, 0, 1)

    private val titles
        get() =
            shadowOf(context.getSystemService(NotificationManager::class.java))
                .allNotifications
                .map { it.extras.getString(Notification.EXTRA_TITLE) }

    @Test
    fun `it goes to the foreground at once, and Android has to start it again if it dies`() {
        shadowOf(context).grantPermissions(BLUETOOTH_CONNECT)
        assertEquals(Service.START_STICKY, restart())
        assertEquals(TrackingNotifications.STATUS_ID, shadowOf(service).lastForegroundNotificationId)
        assertEquals(0x10, service.foregroundServiceType)
        assertEquals(Service.START_STICKY, restart())
        controller.destroy()
    }

    @Test
    fun `when Android does not allow it, it stops and tells the user`() {
        for (reason in listOf(IllegalStateException("From the background"), SecurityException("No permission"))) {
            shadowOf(service).setThrowInStartForeground(reason)
            assertEquals(Service.START_NOT_STICKY, restart())
            assertTrue(shadowOf(service).isStoppedBySelf)
            assertEquals(listOf("The outing is not being tracked"), titles.map { it.toString() })
        }
    }

    @Test
    fun `an update or a restart of the phone without an outing starts nothing`() {
        for (action in listOf(Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_BOOT_COMPLETED)) {
            val event = Intent(action).setPackage(context.packageName)
            assertEquals(1, context.packageManager.queryBroadcastReceivers(event, 0).size, action)
            context.sendBroadcast(event)
            shadowOf(context.mainLooper).idle()
            assertNull(shadowOf(context).peekNextStartedService())
            assertEquals(emptyList(), titles)
        }
    }
}
