package org.pawtrace.app.tracking

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.tracking.TrackingSummary
import org.pawtrace.core.notifications.TrackingNotifications
import javax.inject.Inject

/**
 * Keeps the process alive, with the connection and the position of the user, while the app is not on screen
 * (ADR-005). The work is not here: [CollarTracking] does it in every case.
 */
@AndroidEntryPoint
class MeshForegroundService : Service() {
    @Inject
    lateinit var tracking: CollarTracking

    @Inject
    lateinit var notifications: TrackingNotifications

    @Inject
    lateinit var visibility: AppVisibility

    @Inject
    lateinit var logger: Logger

    private val scope = MainScope()
    private var updates: Job? = null
    private var shown: TrackingSummary? = null

    /**
     * The app calls it each time that it comes to the screen, and Android when it starts the service again
     * after the death of the process.
     */
    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // It has to be the first thing: Android closes the app if it takes long.
        val isAllowed = enterForeground()
        if (isAllowed) {
            tracking.onServiceStarted()
            if (updates == null) updates = scope.launch { tracking.summary.collect(::show) }
        } else {
            tracking.onServiceDenied()
            stopSelf()
        }
        return if (isAllowed) START_STICKY else START_NOT_STICKY
    }

    private fun enterForeground(): Boolean {
        val types = serviceTypes(visibility.isVisibleNow)
        val notification = notifications.status(shown)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(TrackingNotifications.STATUS_ID, notification, types)
            } else {
                startForeground(TrackingNotifications.STATUS_ID, notification)
            }
            return true
        } catch (e: IllegalStateException) {
            logger.log(LogLevel.WARN, "service", "Android does not allow it now", e)
        } catch (e: SecurityException) {
            logger.log(LogLevel.WARN, "service", "A permission is missing", e)
        }
        return false
    }

    private fun show(summary: TrackingSummary) {
        shown = summary
        notifications.update(summary)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
