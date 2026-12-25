package org.pawtrace.core.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.map.CurrentDownload
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class MapDownloadNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifications = MapDownloadNotifications(context)
    private val region =
        OfflineRegion(
            id = RegionId("1"),
            sourceId = MapSourceId("basemap"),
            look = MapLook(MapSourceKind.VECTOR, "© OpenStreetMap"),
            name = "Ordesa",
            bounds = BoundingBox(LatLonE7.ofDegrees(42.5, -0.2), LatLonE7.ofDegrees(42.8, 0.2)),
            minZoom = 0,
            maxZoom = 14,
            status = RegionStatus.DOWNLOADING,
        )

    private fun shown(): List<String> =
        shadowOf(manager).allNotifications.map { notification ->
            listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT)
                .mapNotNull(notification.extras::getString)
                .joinToString(" / ")
        }

    @Test
    fun `it follows the download without sound`() {
        notifications.downloading(CurrentDownload(region, progress = null))
        assertEquals(listOf("Downloading a map / Ordesa"), shown())
        notifications.downloading(CurrentDownload(region, DownloadProgress(done = 126, total = 200)))
        assertEquals(listOf("Downloading a map / Ordesa / 63%"), shown())
        val notification = shadowOf(manager).allNotifications.single()
        assertEquals(63, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            manager.getNotificationChannel(notification.channelId).importance,
        )
        notifications.stopped()
        assertEquals(emptyList(), shown())
    }

    @Test
    fun `it says how each region ended, unless the user did it`() {
        notifications.ended(region.copy(status = RegionStatus.PAUSED))
        notifications.ended(region.copy(status = RegionStatus.RETRYABLE_ERROR))
        assertEquals(emptyList(), shown())
        notifications.ended(region.copy(status = RegionStatus.COMPLETED))
        notifications.ended(region.copy(id = RegionId("2"), name = "Aneto", status = RegionStatus.FATAL_ERROR))
        assertEquals(
            setOf(
                "The map is ready to use offline / Ordesa",
                "The map could not be downloaded. Open the app to see why / Aneto",
            ),
            shown().toSet(),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `it speaks Spanish`() {
        notifications.downloading(CurrentDownload(region, DownloadProgress(done = 1, total = 4)))
        assertEquals(listOf("Descargando un mapa / Ordesa / 25 %"), shown())
    }
}
