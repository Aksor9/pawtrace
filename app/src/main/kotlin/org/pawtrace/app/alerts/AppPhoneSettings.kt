package org.pawtrace.app.alerts

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import org.pawtrace.core.model.Severity
import org.pawtrace.core.notifications.AlertChannels
import org.pawtrace.feature.alerts.PhoneSettings

/** @param context the one of an activity, to come back to it from the settings. */
class AppPhoneSettings(
    private val context: Context,
) : PhoneSettings {
    override fun allowNotifications() =
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )

    override fun changeSound(severity: Severity) = context.startActivity(AlertChannels(context).settings(severity))

    /** Only Android 14 and later can say that it is not allowed. */
    @SuppressLint("InlinedApi")
    override fun allowLockScreen() =
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.fromParts("package", context.packageName, null),
            ),
        )
}
