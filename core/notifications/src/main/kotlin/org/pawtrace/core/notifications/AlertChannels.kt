package org.pawtrace.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import org.pawtrace.core.model.Severity

/**
 * One for each severity (SDD §13.4). The user chooses the sound of each one in the settings of the phone, and
 * the app can not change it later.
 */
class AlertChannels(
    private val context: Context,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** A channel that exists keeps what the user changed in it. */
    fun create() = manager.createNotificationChannels(Severity.entries.map(::channel))

    /** Whether the phone shows something of this severity. */
    internal fun isAllowed(severity: Severity): Boolean {
        val channel = manager.getNotificationChannel(severity.channelId)
        return manager.areNotificationsEnabled() && channel?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Opens the settings of the phone about it. */
    fun settings(severity: Severity): Intent {
        create()
        return Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, severity.channelId)
    }

    private fun channel(severity: Severity) =
        NotificationChannel(severity.channelId, context.getString(severity.channelName), severity.importance).apply {
            description = context.getString(severity.channelDescription)
            enableVibration(severity != Severity.INFO)
            if (severity == Severity.CRITICAL) vibrationPattern = CRITICAL_VIBRATION
        }

    private companion object {
        /** Milliseconds of silence and vibration, one after the other. The phone can be in a backpack. */
        val CRITICAL_VIBRATION = longArrayOf(0, 800, 400, 800, 400, 800)
    }
}

internal val Severity.channelId: String
    get() =
        when (this) {
            Severity.INFO -> "alerts_info"
            Severity.WARNING -> "alerts_warning"
            Severity.CRITICAL -> "alerts_critical"
        }

/** The first one makes no sound. */
private val Severity.importance: Int
    get() =
        when (this) {
            Severity.INFO -> NotificationManager.IMPORTANCE_LOW
            Severity.WARNING -> NotificationManager.IMPORTANCE_DEFAULT
            Severity.CRITICAL -> NotificationManager.IMPORTANCE_HIGH
        }

private val Severity.channelName: Int
    get() =
        when (this) {
            Severity.INFO -> R.string.channel_info
            Severity.WARNING -> R.string.channel_warning
            Severity.CRITICAL -> R.string.channel_critical
        }

private val Severity.channelDescription: Int
    get() =
        when (this) {
            Severity.INFO -> R.string.channel_info_description
            Severity.WARNING -> R.string.channel_warning_description
            Severity.CRITICAL -> R.string.channel_critical_description
        }
