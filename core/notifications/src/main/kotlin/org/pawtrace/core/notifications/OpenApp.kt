package org.pawtrace.core.notifications

import android.app.PendingIntent
import android.content.Context

/** What a tap on a notification does. */
internal fun Context.openApp(): PendingIntent? =
    packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
    }
