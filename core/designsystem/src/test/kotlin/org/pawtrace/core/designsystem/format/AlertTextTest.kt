package org.pawtrace.core.designsystem.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

@RunWith(AndroidJUnit4::class)
class AlertTextTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now: Instant =
        LocalDateTime
            .of(2026, 1, 15, 14, 32)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toKotlinInstant()

    private fun text(
        details: AlertDetails?,
        name: String? = "Luna",
        units: Units = Units.METRIC,
    ): AlertText {
        val event = AlertEvent(AlertEventId("1"), RuleId("1"), Severity.WARNING, now, details = details)
        return context.alertText(event, name, units, now)
    }

    @Test
    fun `the leash says from where it measures`() {
        val fromPhone = AlertDetails.Distance(distanceM = 1240, limitM = 300)
        assertEquals(AlertText("Luna is far away", "1.2 km from you. The limit is 300 m."), text(fromPhone))
        assertEquals(
            "0.8 mi from your node. The limit is 984 ft.",
            text(fromPhone.copy(origin = DistanceOrigin.GATEWAY), units = Units.IMPERIAL).text,
        )
        assertEquals(
            "1.2 km from the marker. The limit is 300 m.",
            text(fromPhone.copy(origin = DistanceOrigin.MARKER)).text,
        )
    }

    @Test
    fun `an approximate time is said`() {
        val doubt = "The collar did not say when it was there, so it can be older."
        val leash = AlertDetails.Distance(400, 300, isTimeApproximate = true)
        assertEquals("400 m from you. The limit is 300 m. $doubt", text(leash).text)
        assertEquals(doubt, text(AlertDetails.Crossing("Farm", GeofenceTrigger.EXIT, isTimeApproximate = true)).text)
    }

    @Test
    fun `a silence says its time, and its day if it is not today`() {
        val today = text(AlertDetails.Silence(now))
        assertEquals("No signal from Luna", today.title)
        assertContains(today.text.orEmpty(), ":32")
        assertFalse("Jan" in today.text.orEmpty())
        assertContains(text(AlertDetails.Silence(now - 2.days)).text.orEmpty(), "January 13")
    }

    @Test
    fun `an animal that does not move says since when, and where it is if someone knows`() {
        val still = AlertDetails.Stillness(now, distanceM = 1240)
        val why = "It may have lost its collar, or need help."
        assertEquals("Luna does not move", text(still).title)
        assertContains(text(still).text.orEmpty(), ":32")
        assertContains(text(still).text.orEmpty(), "It is 1.2 km away. $why")
        val nowhere = text(still.copy(distanceM = null, isTimeApproximate = true)).text.orEmpty()
        assertFalse("away" in nowhere)
        assertContains(nowhere, "$why The collar did not say when")
    }

    @Test
    fun `the gateway has no name`() {
        val lost = text(AlertDetails.Silence(now), name = null)
        assertEquals("No connection with your node", lost.title)
        assertContains(lost.text.orEmpty(), "No positions arrive until it comes back.")
        assertEquals(AlertText("No connection with your node"), text(null, name = null))
    }

    @Test
    fun `every other alert says what was measured`() {
        assertEquals(
            AlertText("The collar of Luna has little battery", "18% left."),
            text(AlertDetails.BatteryLevel(18)),
        )
        assertEquals(AlertText("Luna has left Farm"), text(AlertDetails.Crossing("Farm", GeofenceTrigger.EXIT)))
        assertEquals(AlertText("Luna has entered Farm"), text(AlertDetails.Crossing("Farm", GeofenceTrigger.ENTER)))
        assertEquals(AlertText("Luna has been running for a while", "At 32 km/h."), text(AlertDetails.Pace(32)))
        assertEquals("At 20 mph.", text(AlertDetails.Pace(32), units = Units.IMPERIAL).text)
        assertEquals(AlertText("Alert about Luna"), text(null))
    }

    @Test
    @Config(qualifiers = "es")
    fun `it speaks Spanish`() {
        assertEquals(
            AlertText("Luna está lejos", "A 1,2 km de ti. El límite es 300 m."),
            text(AlertDetails.Distance(1240, 300)),
        )
    }
}
