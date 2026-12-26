package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioPreset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SetupPlanTest {
    private val fromTheShop =
        NodeConfiguration(
            region = "EU_868",
            radioPreset = RadioPreset.LONG_FAST,
            frequencySlot = FrequencySlot.PUBLIC_MESH,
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
        group: GroupChannel? = null,
    ): SetupPlan {
        val snapshot = NodeSnapshot(GatewayInfo(NodeNum(7), "2.7.0"), configuration, capabilities, NodePin("482913"))
        return SetupPlan.of(template, settings, snapshot, group)
    }

    private suspend fun t1000() = JsonHardwareRegistry().capabilitiesOf("TRACKER_T1000_E").assertOk()

    private fun <T : Any> AppSettings.having(
        setting: Setting<T>,
        value: T,
    ) = with(setting, value).assertOk()

    /** S10-T03: the positions go whole in the channel of the group, and in no other one. */
    @ParameterizedTest
    @EnumSource
    fun `every node of the group gets its private channel`(template: NodeTemplate) {
        val group = GroupChannel("Animals", Secret("a key"))
        val public = NodeChannel("LongFast", Secret(byteArrayOf(1)), isPublic = true, positionPrecisionBits = 13)
        val node = fromTheShop.copy(mainChannel = public, positionInOtherChannels = true)
        val plan = plan(HardwareCapabilities.CONSERVATIVE, template, configuration = node, group = group)
        val private = NodeChannel("Animals", Secret("a key"), isPublic = false, positionPrecisionBits = 32)
        assertEquals(private to false, plan.values.mainChannel to plan.values.positionInOtherChannels)
        assertEquals(
            listOf(
                NodeChange(NodeField.MAIN_CHANNEL, NodeValue.Channel(public), NodeValue.Channel(private)),
                NodeChange(NodeField.POSITION_IN_OTHER_CHANNELS, NodeValue.Switch(true), NodeValue.Switch(false)),
            ),
            plan.changes.take(2),
        )
        val ready =
            plan(
                HardwareCapabilities.CONSERVATIVE,
                template,
                configuration = node.updatedWith(plan.values),
                group = group,
            )
        assertEquals(emptyList(), ready.changes)
    }

    /** RF-PRV-09: with the same private channel, the group can use the repeaters of others or stay apart. */
    @ParameterizedTest
    @EnumSource
    fun `the network mode decides where every node of the group talks`(template: NodeTemplate) {
        val group = GroupChannel("Animals", Secret("a key"))
        val shared = plan(HardwareCapabilities.CONSERVATIVE, template, group = group)
        assertEquals(
            RadioPreset.LONG_FAST to FrequencySlot.PUBLIC_MESH,
            shared.values.radioPreset to shared.values.frequencySlot,
        )
        val settings = AppSettings.DEFAULT.having(Defaults.PRV_NETWORK_MODE, NetworkMode.ISOLATED)
        val isolated = plan(HardwareCapabilities.CONSERVATIVE, template, settings, group = group)
        assertEquals(
            listOf(
                NodeChange(
                    NodeField.RADIO_PRESET,
                    NodeValue.Preset(RadioPreset.LONG_FAST),
                    NodeValue.Preset(RadioPreset.MEDIUM_SLOW),
                ),
                NodeChange(
                    NodeField.FREQUENCY_SLOT,
                    NodeValue.Slot(FrequencySlot.PUBLIC_MESH),
                    NodeValue.Slot(FrequencySlot.BY_CHANNEL_NAME),
                ),
            ),
            isolated.changes.take(2),
        )
        assertEquals(shared.values.mainChannel, isolated.values.mainChannel)
    }

    /** RF-PRV-05. */
    @Test
    fun `it says exactly why a node does not hear the group`() {
        val group = GroupChannel("Animals", Secret("a key"))
        val settings = AppSettings.DEFAULT
        val member = fromTheShop.updatedWith(settings.networkOf(group))
        assertEquals(emptyList(), member.differencesWith(group, settings))
        // Its own place is its own business.
        val shy = member.copy(mainChannel = group.asMainChannel(positionPrecisionBits = 0))
        assertEquals(emptyList(), shy.differencesWith(group, settings))
        val stranger =
            member.copy(
                radioPreset = null,
                mainChannel = GroupChannel("Animals", Secret("b")).asMainChannel(32),
            )
        assertEquals(
            listOf(NodeField.RADIO_PRESET, NodeField.MAIN_CHANNEL),
            stranger.differencesWith(group, settings).map { it.field },
        )
    }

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
            assertEquals(NodeTemplate.TRACKER.fields, plan.changes.map { it.field })
            assertEquals(emptySet(), plan.limits)
        }

    @Test
    fun `the same template, in a model without a buzzer`() {
        val plan = plan(simple)
        assertNull(plan.values.externalNotificationBell)
        assertEquals(setOf(PositionFlag.ALTITUDE, PositionFlag.TIMESTAMP), plan.values.positionFlags)
        assertEquals(NodeTemplate.TRACKER.fields - NodeField.EXTERNAL_NOTIFICATION_BELL, plan.changes.map { it.field })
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
        val change = plan(simple).changes.first { it.field == NodeField.POSITION_BROADCAST }
        val expected =
            NodeChange(NodeField.POSITION_BROADCAST, NodeValue.Interval(900), NodeValue.Interval(60))
        assertEquals(expected, change)
        val unknown = plan(simple, configuration = fromTheShop.copy(role = null)).changes.first()
        assertEquals(NodeChange(NodeField.ROLE, null, NodeValue.Role(NodeRole.TRACKER)), unknown)
    }

    @Test
    fun `what the node already has does not change, but it is written with the rest`() {
        val plan = plan(simple, configuration = fromTheShop.copy(role = NodeRole.TRACKER, positionBroadcastSec = 60))
        val fields = plan.changes.map { it.field }
        assertTrue(NodeField.ROLE !in fields && NodeField.POSITION_BROADCAST !in fields)
        assertEquals(NodeRole.TRACKER to 60, plan.values.role to plan.values.positionBroadcastSec)
        assertEquals(emptyList(), plan(simple, configuration = fromTheShop.updatedWith(plan.values)).changes)
    }

    @Test
    fun `the node keeps what the user takes out of the template`() {
        val some = setOf(NodeField.GPS_UPDATE)
        val plan = plan(simple, settings = AppSettings.DEFAULT.having(Defaults.TPL_TRACKER_FIELDS, some))
        assertEquals(NodeConfiguration(gpsUpdateSec = 30), plan.values)
        assertEquals(listOf(NodeField.GPS_UPDATE), plan.changes.map { it.field })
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
        val (own, others) = NodeField.entries.partition { it in template.fields }
        own.forEach { assertNotNull(template.settingOf(it), it.name) }
        others.forEach { assertNull(template.settingOf(it), it.name) }
        assertEquals(own, NodeConfiguration().changesTo(template.valuesIn(AppSettings.DEFAULT)).map { it.field })
    }

    @Test
    fun `the largest number of the firmware is never`() {
        assertTrue(NodeValue.Interval(Int.MAX_VALUE).isNever)
        assertTrue(!NodeValue.Interval(0).isNever)
    }

    /** RF-PRV-08. */
    @ParameterizedTest
    @EnumSource
    fun `no node keeps the PIN of the factory, whatever it is for`(template: NodeTemplate) {
        val profile = DefaultProtocolProfile.value
        val factory = BluetoothAccess.fixed(isOn = true, NodePin(profile.factoryPin), profile)
        val none = BluetoothAccess(isOn = true, BluetoothLock.NONE)
        for (open in listOf(factory, none)) {
            val plan =
                plan(HardwareCapabilities.CONSERVATIVE, template, configuration = fromTheShop.copy(bluetooth = open))
            assertEquals(BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, NodePin("482913")), plan.values.bluetooth)
            assertEquals(
                NodeChange(
                    NodeField.BLUETOOTH,
                    NodeValue.Bluetooth(open.state),
                    NodeValue.Bluetooth(BluetoothState.OWN_PIN),
                ),
                plan.changes.single { it.field == NodeField.BLUETOOTH },
            )
        }
        val screen = BluetoothAccess(isOn = true, BluetoothLock.SCREEN_PIN)
        val plan =
            plan(HardwareCapabilities.CONSERVATIVE, template, configuration = fromTheShop.copy(bluetooth = screen))
        assertTrue(plan.changes.none { it.field == NodeField.BLUETOOTH })
    }
}

private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
