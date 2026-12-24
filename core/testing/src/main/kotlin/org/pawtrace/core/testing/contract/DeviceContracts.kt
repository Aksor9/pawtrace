package org.pawtrace.core.testing.contract

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserLocation
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

public val LocationSourceContract: PortContract<SensorBench<LocationSource, UserLocation>> =
    PortContract {
        case("delivers locations and turns the GPS off after the last collector") { bench ->
            val location = UserLocation(Samples.PLACE, Samples.START, accuracyM = 4.0, altitudeM = 1_650.0)
            checkSensor(bench, bench.source.locations(LocationPace(5.seconds)), location)
        }
        case("says that the location is available") { bench ->
            assertEquals(LocationAvailability.AVAILABLE, bench.source.availability.first())
        }
    }

public val HeadingSourceContract: PortContract<SensorBench<HeadingSource, Heading>> =
    PortContract {
        case("delivers headings and turns the compass off after the last collector") { bench ->
            checkSensor(bench, bench.source.headings, Heading(trueDegrees = 90.0))
        }
    }

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun <V> TestScope.checkSensor(
    bench: SensorBench<*, V>,
    values: Flow<V>,
    value: V,
) {
    assertFalse(bench.isOn)
    val received = async { values.first() }
    runCurrent()
    assertTrue(bench.isOn)
    bench.deliver(value)
    assertEquals(value, received.await())
    runCurrent()
    assertFalse(bench.isOn)
}

private fun notification(id: String) =
    AlertNotification(
        AlertEvent(AlertEventId(id), RuleId("gateway"), Severity.WARNING, Samples.START),
        AlertRule.GatewayDisconnected(RuleCommon(RuleId("gateway"), Severity.WARNING)),
    )

public val NotifierContract: PortContract<NotifierBench> =
    PortContract {
        case("each alert is on screen once, until it is cancelled") { bench ->
            listOf("1", "2", "1").forEach { bench.notifier.show(notification(it)).assertOk() }
            assertEquals(listOf("1", "2"), bench.shown.map { it.value }.sorted())
            bench.notifier.cancel(AlertEventId("1"))
            bench.notifier.cancel(AlertEventId("1"))
            assertEquals(listOf("2"), bench.shown.map { it.value })
        }
        case("says that notifications are blocked") { bench ->
            bench.blockNotifications()
            bench.notifier.show(notification("1")).assertFails(AppError.NotificationsBlocked)
            assertEquals(emptyList(), bench.shown.toList())
        }
    }
