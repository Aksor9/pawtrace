package org.pawtrace.app

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.pawtrace.app.alerts.AppAlertIntents
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.notifications.AlertNotifications
import org.pawtrace.core.notifications.TrackingNotifications

@Module
@InstallIn(SingletonComponent::class)
object NotificationModule {
    @Provides
    fun tracking(
        @ApplicationContext context: Context,
    ): TrackingNotifications = TrackingNotifications(context)

    @Provides
    fun alerts(
        @ApplicationContext context: Context,
        intents: AppAlertIntents,
        settings: SettingsRepository,
        clock: Clock,
    ): Notifier = AlertNotifications(context, intents, settings, clock)
}
