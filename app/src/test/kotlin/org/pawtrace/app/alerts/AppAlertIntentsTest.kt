package org.pawtrace.app.alerts

import android.app.PendingIntent
import android.content.Intent
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.MainActivity
import org.pawtrace.app.PawTraceApplication
import org.pawtrace.app.RealApplication
import org.pawtrace.core.designsystem.format.AlertText
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.map.MapRequest
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** What a tap on an alert opens, with the real app behind. */
@RunWith(AndroidJUnit4::class)
@Config(application = PawTraceApplication::class)
class AppAlertIntentsTest {
    @get:Rule
    val application = RealApplication()

    private val app = ApplicationProvider.getApplicationContext<PawTraceApplication>()
    private val intents = AppAlertIntents(app)

    private val PendingIntent.intent: Intent get() = shadowOf(this).savedIntent

    @Test
    fun `each alert has its own button`() {
        val first = intents.acknowledge(AlertEventId("1"))
        assertNotEquals(first, intents.acknowledge(AlertEventId("2")))
        assertEquals(AcknowledgeReceiver::class.java.name, first.intent.component?.className)
        assertEquals(AlertEventId("1"), AppAlertIntents.alertOf(first.intent))
        assertNull(AppAlertIntents.animalOf(first.intent))
    }

    @Test
    fun `the map opens with the animal, whatever its identifier has`() {
        val id = SubjectId("demo-1001/ñ #2?")
        val intent = intents.showOnMap(id).intent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(id, AppAlertIntents.animalOf(intent))
        assertEquals(MapRequest(id), AppAlertIntents.mapRequestOf(intent))
        assertNull(AppAlertIntents.mapRequestOf(Intent(Intent.ACTION_MAIN)))
    }

    /** The first screen is open to the other apps. */
    @Test
    fun `an address that the app has not written leads nowhere`() {
        listOf("pawtrace:animal", "pawtrace:animal#", "pawtrace:search#%20", "pawtrace:other#luna", "https://a.b/#luna")
            .map { Intent(Intent.ACTION_VIEW, it.toUri()) }
            .forEach { assertNull(AppAlertIntents.mapRequestOf(it), "${it.data}") }
    }

    @Test
    fun `the search starts on the map, where the user sees how it goes`() {
        val id = SubjectId("luna")
        val button = intents.startSearch(id)
        assertNotEquals(intents.showOnMap(id), button)
        assertEquals(MainActivity::class.java.name, button.intent.component?.className)
        assertEquals(MapRequest(id, isSearch = true), AppAlertIntents.mapRequestOf(button.intent))
    }

    @Test
    fun `the button that asks a collar knows whose it is`() {
        val intent = intents.requestPosition(SubjectId("luna")).intent
        assertEquals(RequestPositionReceiver::class.java.name, intent.component?.className)
        assertEquals(SubjectId("luna"), AppAlertIntents.animalOf(intent))
    }

    @Test
    fun `who asks for a position from an alert always gets an answer`() {
        app.sendBroadcast(intents.requestPosition(SubjectId("luna")).intent)
        repeat(500) {
            shadowOf(app.mainLooper).idle()
            if (ShadowToast.shownToastCount() > 0) return@repeat
            Thread.sleep(10)
        }
        assertEquals("That no longer exists.", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `the button works although the app was closed and the alert is gone`() {
        app.sendBroadcast(intents.acknowledge(AlertEventId("1")).intent)
        shadowOf(app.mainLooper).idle()
    }

    @Test
    fun `an alert that is over does not cover the lock screen`() {
        val intent = intents.fullScreen(AlertEventId("1"), AlertText("Luna is far away", "1.2 km from you.")).intent
        ActivityScenario.launch<CriticalAlertActivity>(intent).use { scenario ->
            repeat(500) {
                shadowOf(app.mainLooper).idle()
                if (scenario.state == Lifecycle.State.DESTROYED) return@use
                Thread.sleep(10)
            }
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        }
    }
}
