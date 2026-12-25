package org.pawtrace.core.notifications

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.AlertText
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.device.OutOfSyncNotification
import org.pawtrace.core.domain.settings.AutoSearch
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.NotifierBench
import org.pawtrace.core.testing.contract.NotifierContract
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class AlertNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val settings = InMemorySettingsRepository()
    private val notifier = AlertNotifications(context, Intents(context), settings, FakeClock())
    private val leash =
        AlertEvent(
            AlertEventId("1"),
            RuleId("leash"),
            Severity.WARNING,
            Samples.START,
            SubjectId("luna"),
            details = AlertDetails.Distance(distanceM = 420, limitM = 300),
        )

    /** Says in the action of each intent what it would do. */
    private class Intents(
        private val context: Context,
    ) : AlertIntents {
        override fun acknowledge(id: AlertEventId) = intent("acknowledge ${id.value}")

        override fun showOnMap(id: SubjectId) = intent("show ${id.value}")

        override fun requestPosition(id: SubjectId) = intent("ask ${id.value}")

        override fun startSearch(id: SubjectId) = intent("search ${id.value}")

        override fun fullScreen(
            id: AlertEventId,
            text: AlertText,
        ) = intent("cover ${id.value}: ${text.title}")

        private fun intent(action: String): PendingIntent =
            PendingIntent.getBroadcast(context, 0, Intent(action), PendingIntent.FLAG_IMMUTABLE)
    }

    private fun PendingIntent.saying(): String? = shadowOf(this).savedIntent.action

    private val shown: Notification get() = shadowOf(manager).allNotifications.single()

    private fun show(event: AlertEvent) = runBlocking { notifier.show(AlertNotification(event, "Luna")) }

    @Test
    fun `it behaves as any other notifier`() =
        NotifierContract
            .cases {
                object : NotifierBench {
                    override val notifier =
                        AlertNotifications(context, Intents(context), settings, FakeClock())
                    override val shown
                        get() = manager.activeNotifications.map { AlertEventId(it.tag) }

                    override fun blockNotifications() = shadowOf(manager).setNotificationsEnabled(false)
                }
            }.forEach { case ->
                case.run()
                manager.cancelAll()
            }

    @Test
    fun `each severity has its channel, and only the first one is silent`() {
        AlertChannels(context).create()

        fun importance(id: String) = manager.getNotificationChannel(id).importance
        assertEquals(NotificationManager.IMPORTANCE_LOW, importance("alerts_info"))
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, importance("alerts_warning"))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, importance("alerts_critical"))
        Severity.entries.forEach {
            show(leash.copy(severity = it))
            assertEquals("alerts_${it.name.lowercase()}", shown.channelId)
        }
    }

    @Test
    fun `it says what happens and what the user can do`() {
        show(leash)
        assertEquals("Luna is far away", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("420 m from you. The limit is 300 m.", shown.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Samples.START.toEpochMilliseconds(), shown.`when`)
        assertEquals(
            listOf("Got it" to "acknowledge 1", "View on map" to "show luna", "Request position" to "ask luna"),
            shown.actions.map { "${it.title}" to it.actionIntent.saying() },
        )
        assertEquals("show luna", shown.contentIntent.saying())
        // It would not sound again when a critical one repeats.
        assertEquals(0, shown.flags and Notification.FLAG_ONLY_ALERT_ONCE)
    }

    @Test
    fun `it says which collar did not go back to normal, and takes it to the map`() {
        val collar = NodeNum(7)
        runBlocking { notifier.showOutOfSync(OutOfSyncNotification(collar, SubjectId("luna"), "Luna")) }
        assertEquals("The collar of Luna is out of sync", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("alerts_warning", shown.channelId)
        assertEquals("show luna", shown.contentIntent.saying())
        // It can be updated many times until it is solved.
        assertNotEquals(0, shown.flags and Notification.FLAG_ONLY_ALERT_ONCE)
        runBlocking { notifier.showOutOfSync(OutOfSyncNotification(collar)) }
        assertEquals("The collar of an animal is out of sync", shown.extras.getString(Notification.EXTRA_TITLE))
        runBlocking { notifier.cancelOutOfSync(collar) }
        assertEquals(0, shadowOf(manager).size())
        shadowOf(manager).setNotificationsEnabled(false)
        val result = runBlocking { notifier.showOutOfSync(OutOfSyncNotification(collar)) }
        assertEquals(AppResult.Err(AppError.NotificationsBlocked), result)
    }

    @Test
    fun `a critical one offers the search, unless the app never does it or has already done it`() {
        fun lastAction() = shown.actions.last().let { "${it.title}" to it.actionIntent.saying() }
        val critical = leash.copy(severity = Severity.CRITICAL)
        show(critical)
        assertEquals("Turn on search" to "search luna", lastAction())
        assertEquals(3, shown.actions.size)
        listOf(AutoSearch.NEVER, AutoSearch.ALWAYS).forEach {
            runBlocking { settings.set(Defaults.CMD_SEARCH_MODE_AUTO_ON_CRITICAL, it) }
            show(critical)
            assertEquals("Request position" to "ask luna", lastAction())
        }
    }

    /** One more position is the last thing that the collar needs. */
    @Test
    fun `an alert about the battery does not offer to spend it`() {
        show(leash.copy(details = AlertDetails.BatteryLevel(percent = 9)))
        assertEquals(listOf("Got it", "View on map"), shown.actions.map { "${it.title}" })
    }

    @Test
    fun `an alert about the gateway has nothing to show on the map`() {
        runBlocking { notifier.show(AlertNotification(leash.copy(subjectId = null, details = null))) }
        assertEquals("No connection with your node", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Got it"), shown.actions.map { "${it.title}" })
    }

    @Test
    fun `only a critical one covers the lock screen, and only if the user wants it`() {
        val critical = leash.copy(severity = Severity.CRITICAL)
        show(critical)
        assertNull(shown.fullScreenIntent)
        runBlocking { settings.set(Defaults.ALERT_CRITICAL_FULL_SCREEN, true) }
        show(leash)
        assertNull(shown.fullScreenIntent)
        show(critical)
        assertEquals("cover 1: Luna is far away", assertNotNull(shown.fullScreenIntent).saying())
    }

    @Test
    fun `a channel that the user turned off is also a block`() {
        AlertChannels(context).create()
        manager.getNotificationChannel("alerts_info").importance = NotificationManager.IMPORTANCE_NONE
        assertEquals(
            AppResult.Err(AppError.NotificationsBlocked),
            show(leash.copy(severity = Severity.INFO)),
        )
        assertEquals(AppResult.Ok(Unit), show(leash))
        assertEquals(setOf(Severity.INFO), notifier.access().blocked)
    }

    @Test
    fun `the sound of each severity is in the settings of the phone`() {
        val intent = AlertChannels(context).settings(Severity.CRITICAL)
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
        assertEquals("alerts_critical", intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
        assertNotNull(manager.getNotificationChannel("alerts_critical"))
    }

    @Test
    @Config(qualifiers = "es")
    fun `it speaks Spanish`() {
        show(leash)
        assertEquals("Luna está lejos", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Enterado", "Ver en el mapa", "Pedir la posición"), shown.actions.map { "${it.title}" })
    }
}
