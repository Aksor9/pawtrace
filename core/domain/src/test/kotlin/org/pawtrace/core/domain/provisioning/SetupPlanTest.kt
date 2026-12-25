package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.domain.settings.TemplateField
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SetupPlanTest {
    private val fromTheShop =
        NodeConfiguration(
            region = "EU_868",
            role = NodeRole.CLIENT,
            positionBroadcastSec = 900,
            gpsUpdateSec = 120,
            smartBroadcast = true,
            positionFlags = setOf(PositionFlag.ALTITUDE, PositionFlag.DOP),
            deviceTelemetrySec = 1800,
            externalNotificationBell = false,
        )

    /** Without a buzzer, and with a GPS that says less. */
    private val simple =
        HardwareCapabilities(
            hwModel = "SIMPLE",
            verified = true,
            hasBuzzer = false,
            listensBetweenBroadcasts = true,
            positionFlags = setOf(PositionFlag.ALTITUDE, PositionFlag.TIMESTAMP),
            bluetoothModes = HardwareCapabilities.CONSERVATIVE.bluetoothModes,
        )

    private fun plan(
        capabilities: HardwareCapabilities,
        template: NodeTemplate = NodeTemplate.TRACKER,
        settings: AppSettings = AppSettings.DEFAULT,
        configuration: NodeConfiguration = fromTheShop,
    ) = SetupPlan.of(template, settings, NodeSnapshot(GatewayInfo(NodeNum(7), "2.7.0"), configuration, capabilities))

    private suspend fun t1000() = JsonHardwareRegistry().capabilitiesOf("TRACKER_T1000_E").assertOk()

    private fun <T : Any> AppSettings.having(
        setting: Setting<T>,
        value: T,
    ) = with(setting, value).assertOk()

    @Test
    fun `the template of a collar, in a model that can do everything`() =
        runTest {
            val plan = plan(t1000())
            assertEquals(
                NodeConfiguration(
                    role = NodeRole.TRACKER,
                    positionBroadcastSec = 60,
                    gpsUpdateSec = 30,
                    smartBroadcast = false,
                    positionFlags = Defaults.TPL_TRACKER_POSITION_FLAGS.default,
                    deviceTelemetrySec = 900,
                    externalNotificationBell = true,
                ),
                plan.values,
            )
            assertEquals(TemplateField.entries, plan.changes.map { it.field })
            assertEquals(emptySet(), plan.limits)
        }

    @Test
    fun `the same template, in a model without a buzzer`() {
        val plan = plan(simple)
        assertNull(plan.values.externalNotificationBell)
        assertEquals(setOf(PositionFlag.ALTITUDE, PositionFlag.TIMESTAMP), plan.values.positionFlags)
        assertEquals(TemplateField.entries - TemplateField.EXTERNAL_NOTIFICATION_BELL, plan.changes.map { it.field })
        assertEquals(setOf(TemplateLimit.NO_BUZZER, TemplateLimit.POSITION_FLAGS), plan.limits)
    }

    @Test
    fun `a model that nobody has described does not promise that it rings`() {
        val plan = plan(HardwareCapabilities.CONSERVATIVE)
        assertNull(plan.values.externalNotificationBell)
        assertEquals(Defaults.TPL_TRACKER_POSITION_FLAGS.default, plan.values.positionFlags)
        assertEquals(setOf(TemplateLimit.UNKNOWN_BUZZER), plan.limits)
    }

    @Test
    fun `any model can stop ringing`() {
        val settings = AppSettings.DEFAULT.having(Defaults.TPL_TRACKER_EXTERNAL_NOTIFICATION_BELL, false)
        val plan = plan(simple, settings = settings, configuration = fromTheShop.copy(externalNotificationBell = true))
        assertEquals(false, plan.values.externalNotificationBell)
        assertTrue(TemplateLimit.NO_BUZZER !in plan.limits)
    }

    @Test
    fun `each change says how it was and how it will be`() {
        val change = plan(simple).changes.first { it.field == TemplateField.POSITION_BROADCAST }
        val expected =
            NodeChange(TemplateField.POSITION_BROADCAST, NodeValue.Interval(900), NodeValue.Interval(60))
        assertEquals(expected, change)
        val unknown = plan(simple, configuration = fromTheShop.copy(role = null)).changes.first()
        assertEquals(NodeChange(TemplateField.ROLE, null, NodeValue.Role(NodeRole.TRACKER)), unknown)
    }

    @Test
    fun `what the node already has does not change, but it is written with the rest`() {
        val plan = plan(simple, configuration = fromTheShop.copy(role = NodeRole.TRACKER, positionBroadcastSec = 60))
        val fields = plan.changes.map { it.field }
        assertTrue(TemplateField.ROLE !in fields && TemplateField.POSITION_BROADCAST !in fields)
        assertEquals(NodeRole.TRACKER to 60, plan.values.role to plan.values.positionBroadcastSec)
        assertEquals(emptyList(), plan(simple, configuration = fromTheShop.updatedWith(plan.values)).changes)
    }

    @Test
    fun `the node keeps what the user takes out of the template`() {
        val some = setOf(TemplateField.GPS_UPDATE)
        val plan = plan(simple, settings = AppSettings.DEFAULT.having(Defaults.TPL_TRACKER_FIELDS, some))
        assertEquals(NodeConfiguration(gpsUpdateSec = 30), plan.values)
        assertEquals(listOf(TemplateField.GPS_UPDATE), plan.changes.map { it.field })
        assertTrue(plan(simple, settings = AppSettings.DEFAULT.having(Defaults.TPL_TRACKER_FIELDS, emptySet())).isEmpty)
    }

    /** Otherwise the app would ignore it as soon as the user stops. */
    @Test
    fun `at rest, the position of the gateway is always recent enough to replace that of the phone`() {
        val maxAge = Defaults.ALERT_USER_POSITION_MAX_AGE_SEC.default
        val values = NodeTemplate.GATEWAY.valuesIn(AppSettings.DEFAULT)
        assertTrue(checkNotNull(values.positionBroadcastSec) + checkNotNull(values.gpsUpdateSec) <= maxAge)
        assertTrue(PositionFlag.DOP in values.positionFlags.orEmpty())
    }

    @Test
    fun `a repeater talks little and does not go before the others`() {
        val values = NodeTemplate.REPEATER.valuesIn(AppSettings.DEFAULT)
        assertEquals(NodeRole.ROUTER_LATE, values.role)
        assertEquals(43_200, values.positionBroadcastSec)
        assertNull(values.externalNotificationBell)
    }

    @ParameterizedTest
    @EnumSource
    fun `a template has a setting for each thing that it can write, and only for them`(template: NodeTemplate) {
        val (own, others) = TemplateField.entries.partition { it in template.fields }
        own.forEach { assertNotNull(template.settingOf(it), it.name) }
        others.forEach { assertNull(template.settingOf(it), it.name) }
        assertEquals(own, NodeConfiguration().changesTo(template.valuesIn(AppSettings.DEFAULT)).map { it.field })
    }

    @Test
    fun `the largest number of the firmware is never`() {
        assertTrue(NodeValue.Interval(Int.MAX_VALUE).isNever)
        assertTrue(!NodeValue.Interval(0).isNever)
    }
}

private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
