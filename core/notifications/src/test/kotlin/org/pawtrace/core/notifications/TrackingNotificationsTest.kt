package org.pawtrace.core.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.tracking.TrackingSummary
import org.pawtrace.core.model.GatewayTarget
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class TrackingNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifications = TrackingNotifications(context)
    private val target = GatewayTarget.Tcp("node.local", 4403)

    private val Notification.title: String? get() = extras.getString(Notification.EXTRA_TITLE)
    private val Notification.text: String? get() = extras.getString(Notification.EXTRA_TEXT)

    private fun title(connection: ConnectionState): String? = notifications.status(TrackingSummary(connection)).title

    @Test
    fun `it tells how the connection goes`() {
        assertEquals("Starting to track", notifications.status(null).title)
        assertEquals("Not connected", title(ConnectionState.Idle))
        assertEquals("Connecting to your node", title(ConnectionState.Connecting(target)))
        assertEquals("Looking for your node", title(ConnectionState.Connecting(target, failures = 1)))
        assertEquals(
            "Not connected. Open the app to fix it",
            title(ConnectionState.Failed(ConnectionFailure.BLUETOOTH_OFF)),
        )
    }

    @Test
    fun `it counts the animals only if there is any`() {
        assertNull(notifications.status(TrackingSummary()).text)
        assertEquals(
            "0 of 1 animal with a recent position",
            notifications.status(TrackingSummary(live = 0, total = 1)).text,
        )
        assertEquals(
            "2 of 3 animals with a recent position",
            notifications.status(TrackingSummary(live = 2, total = 3)).text,
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `it speaks Spanish`() {
        assertEquals("Sin conexión", title(ConnectionState.Idle))
        assertEquals(
            "2 de 3 animales con posición reciente",
            notifications.status(TrackingSummary(live = 2, total = 3)).text,
        )
    }

    @Test
    fun `the status makes no sound, and each change replaces the last one`() {
        notifications.update(TrackingSummary())
        notifications.update(TrackingSummary(live = 1, total = 1))
        val shown = shadowOf(manager).allNotifications.single()
        assertEquals("1 of 1 animal with a recent position", shown.text)
        assertTrue(shown.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(shown.channelId).importance)
    }

    @Test
    fun `the warning about resuming is another notification, and it goes away`() {
        notifications.update(TrackingSummary())
        notifications.askToResume()
        val warning = shadowOf(manager).allNotifications.single { it.title == "The outing is not being tracked" }
        assertEquals("Tap to resume tracking", warning.text)
        assertNotEquals("service_status", warning.channelId)
        notifications.forgetResume()
        assertEquals(1, shadowOf(manager).size())
    }
}
