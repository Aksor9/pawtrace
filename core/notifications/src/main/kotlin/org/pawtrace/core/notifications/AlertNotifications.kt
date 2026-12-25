package org.pawtrace.core.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.designsystem.format.AlertText
import org.pawtrace.core.designsystem.format.alertText
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.device.OutOfSyncNotification
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.search.needsSearch
import org.pawtrace.core.domain.settings.AutoSearch
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.designsystem.R as DesignR

/** What a tap on an alert does. The app knows its screens, and this module does not. */
interface AlertIntents {
    /** Without opening the app. */
    fun acknowledge(id: AlertEventId): PendingIntent

    fun showOnMap(id: SubjectId): PendingIntent

    /** Without opening the app. */
    fun requestPosition(id: SubjectId): PendingIntent

    /** On the map, where the user sees how it goes. The first time, it says what it costs. */
    fun startSearch(id: SubjectId): PendingIntent

    /** What covers the lock screen, if the user wants it. */
    fun fullScreen(
        id: AlertEventId,
        text: AlertText,
    ): PendingIntent
}

/** The alerts, also with the app closed (SDD §13.4). */
class AlertNotifications(
    private val context: Context,
    private val intents: AlertIntents,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : Notifier {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val channels = AlertChannels(context)

    override suspend fun show(notification: AlertNotification): AppResult<Unit> {
        channels.create()
        if (!channels.isAllowed(notification.event.severity)) return AppResult.Err(AppError.NotificationsBlocked)
        val current = settings.settings.first()
        val event = notification.event
        val text = context.alertText(event, notification.subjectName, current[Defaults.UI_UNITS], clock.now())
        val offersSearch =
            event.needsSearch && current[Defaults.CMD_SEARCH_MODE_AUTO_ON_CRITICAL] == AutoSearch.ASK
        val builder = event.toBuilder(text, offersSearch)
        if (event.severity == Severity.CRITICAL && current[Defaults.ALERT_CRITICAL_FULL_SCREEN]) {
            builder.setFullScreenIntent(intents.fullScreen(event.id, text), true)
        }
        manager.notify(event.id.value, ID, builder.build())
        return AppResult.Ok(Unit)
    }

    override fun access(): NotificationAccess {
        channels.create()
        return NotificationAccess(
            blocked = Severity.entries.filterNot(channels::isAllowed).toSet(),
            canCoverLockScreen =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent(),
        )
    }

    override suspend fun cancel(id: AlertEventId) = manager.cancel(id.value, ID)

    override suspend fun showOutOfSync(notification: OutOfSyncNotification): AppResult<Unit> {
        channels.create()
        if (!channels.isAllowed(Severity.WARNING)) return AppResult.Err(AppError.NotificationsBlocked)
        val name = notification.name ?: context.getString(R.string.out_of_sync_unknown)
        val text = context.getString(R.string.out_of_sync_text)
        val builder =
            Notification
                .Builder(context, Severity.WARNING.channelId)
                .setSmallIcon(R.drawable.ic_alert)
                .setContentTitle(context.getString(R.string.out_of_sync_title, name))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(notification.subject?.let(intents::showOnMap) ?: context.openApp())
                .setOnlyAlertOnce(true)
        manager.notify(notification.collar.tag, OUT_OF_SYNC_ID, builder.build())
        return AppResult.Ok(Unit)
    }

    override suspend fun cancelOutOfSync(collar: NodeNum) = manager.cancel(collar.tag, OUT_OF_SYNC_ID)

    private val NodeNum.tag: String get() = value.toString()

    /** Showing it again makes its sound again, and that is what the repetition of a critical one is. */
    private fun AlertEvent.toBuilder(
        text: AlertText,
        offersSearch: Boolean,
    ): Notification.Builder {
        val map = subjectId?.let(intents::showOnMap)
        val builder =
            Notification
                .Builder(context, severity.channelId)
                .setSmallIcon(R.drawable.ic_alert)
                .setContentTitle(text.title)
                .setContentText(text.text)
                .setStyle(Notification.BigTextStyle().bigText(text.text))
                .setContentIntent(map ?: context.openApp())
                .setWhen(triggeredAt.toEpochMilliseconds())
                .setShowWhen(true)
                .addAction(action(R.string.alert_acknowledge, intents.acknowledge(id)))
        if (severity == Severity.CRITICAL) builder.setCategory(Notification.CATEGORY_ALARM)
        if (map != null) builder.addAction(action(R.string.alert_show_on_map, map))
        // Android shows three at most. With little battery, more positions are the last thing that the collar needs.
        subjectId?.takeUnless { details is AlertDetails.BatteryLevel }?.let {
            val help =
                if (offersSearch) {
                    action(DesignR.string.search_start, intents.startSearch(it))
                } else {
                    action(DesignR.string.request_position, intents.requestPosition(it))
                }
            builder.addAction(help)
        }
        return builder
    }

    /** Since Android 7 nobody sees the icons of the buttons. */
    private fun action(
        label: Int,
        intent: PendingIntent,
    ): Notification.Action =
        Notification.Action
            .Builder(Icon.createWithResource(context, R.drawable.ic_alert), context.getString(label), intent)
            .build()

    private companion object {
        /** The other ones are in [TrackingNotifications] and [MapDownloadNotifications]. */
        const val ID = 5
        const val OUT_OF_SYNC_ID = 6
    }
}
