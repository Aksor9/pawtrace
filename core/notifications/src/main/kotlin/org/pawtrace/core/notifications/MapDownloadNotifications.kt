package org.pawtrace.core.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import org.pawtrace.core.domain.map.CurrentDownload
import org.pawtrace.core.domain.map.MapDownloadNotices
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionStatus
import kotlin.math.roundToInt

/** The progress of a map download, and how it ended (SDD §13.4). */
class MapDownloadNotifications(
    private val context: Context,
) : MapDownloadNotices {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun downloading(current: CurrentDownload) {
        val progress = current.progress
        val percent = ((progress?.fraction ?: 0f) * WHOLE).roundToInt()
        val builder =
            builder(R.string.map_downloading, current.region)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setOngoing(true)
                .setProgress(WHOLE, percent, progress == null)
        if (progress != null) builder.setSubText(context.getString(R.string.map_percent, percent))
        manager.notify(PROGRESS_ID, builder.build())
    }

    override fun stopped() = manager.cancel(PROGRESS_ID)

    /** If it was cancelled or paused, the user already knows. */
    override fun ended(region: OfflineRegion) {
        val title =
            when {
                region.status == RegionStatus.COMPLETED -> R.string.map_ready
                region.status == RegionStatus.FATAL_ERROR -> R.string.map_failed
                else -> return
            }
        // One for each region, so that the result of one does not hide that of another.
        manager.notify(region.id.value, RESULT_ID, builder(title, region).setAutoCancel(true).build())
    }

    private fun builder(
        title: Int,
        region: OfflineRegion,
    ): Notification.Builder {
        val name = context.getString(R.string.channel_maps)
        val channel = NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
        return Notification
            .Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_map_download)
            .setContentTitle(context.getString(title))
            .setContentText(region.name)
            .setContentIntent(context.openApp())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
    }

    private companion object {
        /** The other ones are in [TrackingNotifications]. */
        const val PROGRESS_ID = 3
        const val RESULT_ID = 4
        const val CHANNEL = "map_downloads"
        const val WHOLE = 100
    }
}
