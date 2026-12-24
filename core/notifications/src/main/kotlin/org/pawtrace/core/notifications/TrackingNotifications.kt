package org.pawtrace.core.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.tracking.TrackingSummary

/** What the user sees about the tracking while the app is not on screen (SDD §13.4). */
class TrackingNotifications(
    private val context: Context,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** The one of the service, which is there as long as it works. Without a [summary] it is just starting. */
    fun status(summary: TrackingSummary?): Notification {
        createChannel(STATUS_CHANNEL, R.string.channel_status, NotificationManager.IMPORTANCE_LOW)
        val builder =
            builder(STATUS_CHANNEL)
                .setContentTitle(context.getString(summary?.connection?.title ?: R.string.status_starting))
                .setContentText(summary?.animals())
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
        // Without this, Android can wait ten seconds before it shows it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    fun update(summary: TrackingSummary) = manager.notify(STATUS_ID, status(summary))

    /** The outing goes on, but Android does not let the app track it until the user opens it (REV-19). */
    fun askToResume() {
        createChannel(WARNING_CHANNEL, R.string.channel_warning, NotificationManager.IMPORTANCE_DEFAULT)
        val notification =
            builder(WARNING_CHANNEL)
                .setContentTitle(context.getString(R.string.resume_title))
                .setContentText(context.getString(R.string.resume_text))
                .setAutoCancel(true)
                .build()
        manager.notify(RESUME_ID, notification)
    }

    fun forgetResume() = manager.cancel(RESUME_ID)

    /** A channel that exists keeps what the user changed in it. */
    private fun createChannel(
        id: String,
        name: Int,
        importance: Int,
    ) {
        val channel = NotificationChannel(id, context.getString(name), importance)
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    private fun builder(channel: String): Notification.Builder =
        Notification
            .Builder(context, channel)
            .setSmallIcon(R.drawable.ic_tracking)
            .setContentIntent(openApp())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)

    private fun openApp(): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }

    private fun TrackingSummary.animals(): String? =
        if (total == 0) null else context.resources.getQuantityString(R.plurals.animals_live, total, live, total)

    private val ConnectionState.title: Int
        get() =
            when (this) {
                is ConnectionState.Ready -> R.string.status_ready
                is ConnectionState.Incompatible -> R.string.status_incompatible
                is ConnectionState.Active -> if (failures == 0) R.string.status_connecting else R.string.status_lost
                is ConnectionState.Failed -> R.string.status_failed
                else -> R.string.status_idle
            }

    companion object {
        const val STATUS_ID = 1
        private const val RESUME_ID = 2
        private const val STATUS_CHANNEL = "service_status"
        private const val WARNING_CHANNEL = "alerts_warning"
    }
}
