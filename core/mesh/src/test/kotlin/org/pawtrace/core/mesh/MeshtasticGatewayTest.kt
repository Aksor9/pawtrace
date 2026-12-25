package org.pawtrace.core.mesh

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.AdminMessage.ModuleConfigType
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.BluetoothConfig
import org.meshtastic.proto.Config.BluetoothConfig.PairingMode
import org.meshtastic.proto.Config.LoRaConfig
import org.meshtastic.proto.Config.LoRaConfig.ModemPreset
import org.meshtastic.proto.Config.PositionConfig
import org.meshtastic.proto.Config.SecurityConfig
import org.meshtastic.proto.ModuleConfig
import org.meshtastic.proto.ModuleConfig.ExternalNotificationConfig
import org.meshtastic.proto.ModuleSettings
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Routing
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.mesh.protocol.AnsweringMesh
import org.pawtrace.core.mesh.protocol.COLLAR
import org.pawtrace.core.mesh.protocol.Capture
import org.pawtrace.core.mesh.protocol.Fixtures
import org.pawtrace.core.mesh.protocol.GATEWAY
import org.pawtrace.core.mesh.protocol.NEIGHBOUR
import org.pawtrace.core.mesh.protocol.RecordedNode
import org.pawtrace.core.mesh.protocol.START
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.access
import org.pawtrace.core.mesh.protocol.channelOf
import org.pawtrace.core.mesh.protocol.configuration
import org.pawtrace.core.mesh.protocol.database
import org.pawtrace.core.mesh.protocol.node
import org.pawtrace.core.mesh.protocol.nodeInfo
import org.pawtrace.core.mesh.transport.LinkException
import org.pawtrace.core.mesh.transport.LinkFailure
import org.pawtrace.core.mesh.transport.Phone
import org.pawtrace.core.mesh.transport.ProfileTransport
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.testing.contract.ContractCase
import org.pawtrace.core.testing.contract.MeshGatewayBench
import org.pawtrace.core.testing.contract.MeshGatewayContract
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val target = GatewayTarget.Ble("24:6F:28:AA:BB:CC")

private fun reachableNode(mesh: AnsweringMesh): RecordedNode =
    RecordedNode(
        listOf(configuration(), database(nodeInfo(COLLAR) { user = Fixtures.luna })),
        answer = mesh::answer,
    )

/** The clock moves together with the delays. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.gatewayOf(node: RecordedNode): MeshtasticGateway =
    MeshtasticGateway(
        backgroundScope,
        InMemorySettingsRepository(),
        Clock { START + 2.minutes + currentTime.milliseconds },
        SilentLogger,
        PhoneNear(node),
    )

/** The key of one byte means the one that everyone knows. */
private val EVERYONE = byteArrayOf(1).toByteString()

private val secretKey = Secret(ByteArray(32) { it.toByte() })

private val homeKey = ByteArray(32) { 1 }.toByteString()
private val collarKey = ByteArray(32) { 2 }.toByteString()

private val nearby = NearbyGateway(target, "Pocket", rssi = -60)

/** A phone with everything allowed, and one node close to it. */
private class PhoneNear(
    private val node: RecordedNode,
) : Phone {
    override fun search(
        profile: ProtocolProfile,
        limit: Duration,
    ): Flow<AppResult<List<NearbyGateway>>> =
        flow {
            emit(AppResult.Ok(listOf(nearby)))
            delay(limit)
        }

    override fun transport(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): ProfileTransport? = if (target is GatewayTarget.Ble) node.transport(profile) else null

    override fun blocker(target: GatewayTarget): Flow<ConnectionFailure?> = MutableStateFlow(null)
}

@RunWith(Parameterized::class)
class MeshtasticGatewayContractTest(
    @Suppress("unused") private val name: String,
    private val case: ContractCase,
) {
    @Test
    fun contract() = case.run()

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> =
            MeshGatewayContract
                .cases { MeshGatewayBench(gatewayOf(reachableNode(AnsweringMesh())), target) }
                .map { arrayOf(it.name, it) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MeshtasticGatewayTest {
    private val mesh = AnsweringMesh()
    private val node = reachableNode(mesh)
    private val events = mutableListOf<MeshEvent>()

    private suspend fun TestScope.connected(): MeshGateway {
        val gateway = gatewayOf(node)
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { gateway.events.collect(events::add) }
        assertIs<AppResult.Ok<*>>(gateway.connect(target, DefaultProtocolProfile.value))
        return gateway
    }

    private fun AppResult<CommandHandle>.statuses(): List<CommandStatus> {
        val command = assertIs<AppResult.Ok<CommandHandle>>(this).value
        return events.filterIsInstance<MeshEvent.CommandResult>().filter { it.command == command }.map { it.status }
    }

    @Test
    fun `a gateway that it can not reach is refused`() =
        runTest {
            val result = gatewayOf(node).connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            assertEquals(AppResult.Err(AppError.InvalidInput("target")), result)
        }

    @Test
    fun `a search lasts what the settings say, and shows it while there is no connection`() =
        runTest {
            val gateway = gatewayOf(node)
            val found = mutableListOf<AppResult<List<NearbyGateway>>>()
            val search = backgroundScope.launch { gateway.search(DefaultProtocolProfile.value).collect(found::add) }
            runCurrent()
            assertEquals(ConnectionState.Scanning, gateway.connectionState.value)
            assertEquals(AppResult.Ok(listOf(nearby)), found.single())
            search.join()
            assertEquals(Defaults.CONN_SCAN_TIMEOUT_SEC.default * 1000L, currentTime)
            assertEquals(ConnectionState.Idle, gateway.connectionState.value)
        }

    @Test
    fun `a search does not hide the connection`() =
        runTest {
            val gateway = connected()
            gateway.search(DefaultProtocolProfile.value).first()
            assertIs<ConnectionState.Ready>(gateway.connectionState.value)
        }

    @Test
    fun `asking for a position brings it`() =
        runTest {
            val command = connected().requestPosition(COLLAR.node)
            runCurrent()
            assertEquals(listOf(CommandStatus.SENT, CommandStatus.ANSWERED), command.statuses())
            val fix = events.filterIsInstance<MeshEvent.PositionReceived>().single().fix
            assertEquals(COLLAR.node to LatLonE7(426_500_000, 5_100_000), fix.nodeNum to fix.position)
        }

    @Test
    fun `a collar that does not answer in the time of the settings`() =
        runTest {
            mesh.silent += COLLAR
            val command = connected().requestPosition(COLLAR.node)
            advanceTimeBy(Defaults.CMD_TIMEOUT_SEC.default.seconds - 1.seconds)
            assertEquals(listOf(CommandStatus.SENT), command.statuses())
            advanceTimeBy(2.seconds)
            assertEquals(listOf(CommandStatus.SENT, CommandStatus.EXPIRED), command.statuses())
        }

    @Test
    fun `the gateway says if more packets fit`() =
        runTest {
            mesh.free = 0
            connected().requestPosition(COLLAR.node)
            runCurrent()
            assertEquals(MeshEvent.QueueReported(free = 0), events.filterIsInstance<MeshEvent.QueueReported>().last())
        }

    @Test
    fun `a collar without a position says so`() =
        runTest {
            mesh.refusal = Routing.Error.NO_RESPONSE
            val command = connected().requestPosition(COLLAR.node)
            runCurrent()
            assertEquals(listOf(CommandStatus.SENT, CommandStatus.FAILED), command.statuses())
            val end = events.filterIsInstance<MeshEvent.CommandResult>().last()
            assertEquals(AppError.NoPosition, end.error)
        }

    @Test
    fun `a command does not outlive the connection`() =
        runTest {
            mesh.silent += COLLAR
            val gateway = connected()
            val command = gateway.requestPosition(COLLAR.node)
            val text = gateway.sendText(COLLAR.node, "hi")
            node.hangUp(LinkException(LinkFailure.LOST))
            runCurrent()
            assertEquals(CommandStatus.FAILED, command.statuses().last())
            assertEquals(CommandStatus.FAILED, text.statuses().last())
            assertEquals(AppResult.Err(AppError.NotConnected), gateway.requestPosition(COLLAR.node))
        }

    @Test
    fun `the gateway can not ask itself`() =
        runTest {
            assertEquals(AppResult.Err(AppError.InvalidInput("node")), connected().requestPosition(GATEWAY.node))
        }

    @Test
    fun `a text goes to its node and nobody else`() =
        runTest {
            val command = connected().sendText(COLLAR.node, "\u0007")
            runCurrent()
            val sent = node.packets.single { it.decoded?.portnum == PortNum.TEXT_MESSAGE_APP }
            assertEquals(COLLAR to "\u0007", sent.to to sent.decoded?.payload?.utf8())
            assertEquals(CommandStatus.ACKNOWLEDGED, command.statuses().last())
        }

    @Test
    fun `a text that is too long or that nobody confirms`() =
        runTest {
            val gateway = connected()
            assertEquals(AppResult.Err(AppError.InvalidInput("text")), gateway.sendText(COLLAR.node, "a".repeat(300)))
            mesh.silent += NEIGHBOUR
            val command = gateway.sendText(NEIGHBOUR.node, "hi")
            advanceTimeBy(2.minutes)
            assertEquals(CommandStatus.EXPIRED, command.statuses().last())
        }

    /** Some versions of the firmware say it before the time is over, and others after it (2.8). */
    @Test
    fun `it expires too when the gateway is the one that gives up`() =
        runTest {
            mesh.refusal = Routing.Error.MAX_RETRANSMIT
            val gateway = connected()
            val request = gateway.requestPosition(COLLAR.node)
            val text = gateway.sendText(COLLAR.node, "hi")
            runCurrent()
            assertEquals(CommandStatus.EXPIRED, request.statuses().last())
            assertEquals(CommandStatus.EXPIRED, text.statuses().last())
        }

    @Test
    fun `a capture has what the node sends since the next connection`() =
        runTest {
            val gateway = gatewayOf(node)
            gateway.capture.start()
            gateway.connect(target, DefaultProtocolProfile.value)
            gateway.capture.stop()
            val messages = Capture.parse(gateway.capture.read()).messages.map { it.content }
            assertEquals(1, messages.count { it.my_info != null })
            assertEquals(2, messages.count { it.config_complete_id != null })
        }

    @Test
    fun `it only changes what it is asked to`() =
        runTest {
            val gateway = connected()
            mesh.configs[ConfigType.LORA_CONFIG] = loraOf(LoRaConfig.RegionCode.UNSET)
            mesh.channels[0] = channelOf(0, "", EVERYONE, Channel.Role.PRIMARY)
            val wanted =
                NodeConfiguration(
                    region = "EU_868",
                    radioPreset = RadioPreset.LONG_FAST,
                    frequencySlot = FrequencySlot.PUBLIC_MESH,
                    name = NodeName("Luna", "Luna"),
                    administrators = setOf(PublicKey(homeKey.base64())),
                    mainChannel = NodeChannel("Animals", secretKey, isPublic = false, positionPrecisionBits = 32),
                    positionInOtherChannels = false,
                    role = NodeRole.TRACKER,
                    positionBroadcastSec = 60,
                    gpsUpdateSec = 30,
                    smartBroadcast = false,
                    positionFlags = setOf(PositionFlag.ALTITUDE, PositionFlag.DOP, PositionFlag.TIMESTAMP),
                    deviceTelemetrySec = 1800,
                    externalNotificationBell = true,
                    bluetooth = BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, NodePin("482913")),
                )
            assertEquals(null, assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value.region)
            assertEquals(AppResult.Ok(Unit), gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(wanted)))
            assertEquals(9, mesh.writes.size)
            assertEquals(AppResult.Ok(wanted), gateway.readLocalConfig())
            assertEquals(
                5,
                mesh.configs
                    .getValue(ConfigType.LORA_CONFIG)
                    .lora
                    ?.hop_limit,
            )

            val pace = ConfigChangeSet(NodeConfiguration(positionBroadcastSec = 15))
            assertEquals(AppResult.Ok(Unit), gateway.writeConfig(AdminTarget.Local, pace))
            assertEquals(10, mesh.writes.size)
            assertEquals(AppResult.Ok(wanted.copy(positionBroadcastSec = 15)), gateway.readLocalConfig())
        }

    /** RF-PRV-09: another preset or a channel with a name moves the node to another frequency. */
    @Test
    fun `the frequency of a node`() =
        runTest {
            val gateway = connected()

            suspend fun slot() =
                assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value.frequencySlot
            mesh.configs[ConfigType.LORA_CONFIG] = loraOf(LoRaConfig.RegionCode.US)
            assertEquals(FrequencySlot.BY_CHANNEL_NAME, slot())
            mesh.configs[ConfigType.LORA_CONFIG] = loraOf(LoRaConfig.RegionCode.US) { override_frequency = 910.5f }
            assertEquals(FrequencySlot.OTHER, slot())

            val shared = NodeConfiguration(frequencySlot = FrequencySlot.PUBLIC_MESH)
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(shared))
            // That of the public mesh of the United States, as the documentation of Meshtastic says.
            assertEquals(20 to 0f, lora().run { channel_num to override_frequency })
            assertEquals(FrequencySlot.PUBLIC_MESH, slot())
            mesh.configs[ConfigType.LORA_CONFIG] = loraOf(LoRaConfig.RegionCode.US) { channel_num = 21 }
            assertEquals(FrequencySlot.OTHER, slot())

            val isolated =
                NodeConfiguration(
                    radioPreset = RadioPreset.MEDIUM_SLOW,
                    frequencySlot = FrequencySlot.BY_CHANNEL_NAME,
                )
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(isolated))
            assertEquals(ModemPreset.MEDIUM_SLOW to 0, lora().run { modem_preset to channel_num })
            assertEquals(5, lora().hop_limit)
        }

    @Test
    fun `a preset that somebody chose by hand is not one of the list`() =
        runTest {
            mesh.configs[ConfigType.LORA_CONFIG] = loraOf(LoRaConfig.RegionCode.EU_868) { use_preset = false }
            val before = assertIs<AppResult.Ok<NodeConfiguration>>(connected().readLocalConfig()).value
            assertEquals(null, before.radioPreset)
        }

    private fun lora(): LoRaConfig = checkNotNull(mesh.configs.getValue(ConfigType.LORA_CONFIG).lora)

    /** The private key of the node goes back as it came, or the node would be another one. */
    @Test
    fun `a new administrator leaves the rest of the security as it is`() =
        runTest {
            val before =
                SecurityConfig
                    .Builder()
                    .apply {
                        private_key = "its own".encodeUtf8()
                        serial_enabled = true
                        admin_key = listOf(ByteString.EMPTY, collarKey)
                    }.build()
            mesh.configs[ConfigType.SECURITY_CONFIG] = Config.Builder().apply { security = before }.build()
            val gateway = connected()
            val known = assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value.administrators
            assertEquals(setOf(PublicKey(collarKey.base64())), known)
            val both = known.orEmpty() + PublicKey(homeKey.base64())
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(administrators = both)))
            assertEquals(
                before.newBuilder().apply { admin_key = listOf(collarKey, homeKey) }.build(),
                mesh.configs.getValue(ConfigType.SECURITY_CONFIG).security,
            )
        }

    @Test
    fun `a new name leaves the rest of the owner as it is`() =
        runTest {
            mesh.owner =
                Fixtures.luna
                    .newBuilder()
                    .apply { is_licensed = true }
                    .build()
            val name = NodeName("Kira", "K")
            connected().writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(name = name)))
            val expected =
                Fixtures.luna
                    .newBuilder()
                    .apply {
                        is_licensed = true
                        long_name = "Kira"
                        short_name = "K"
                    }.build()
            assertEquals(expected, mesh.owner)
        }

    @Test
    fun `each node can be told how to talk to the other`() =
        runTest {
            val contact = NodeContact(COLLAR.node, NodeName("Luna", "Luna"), PublicKey(collarKey.base64()))
            assertEquals(AppResult.Ok(Unit), connected().introduce(contact))
            val told = mesh.contacts.single()
            assertEquals(COLLAR to true, told.node_num to told.manually_verified)
            assertEquals("Luna" to collarKey, told.user?.let { it.long_name to it.public_key })
        }

    /** A collar out of the box has neither region nor key, and then it is not a gateway. */
    @Test
    fun `a new node can be set up, and says who it is when it has a key`() =
        runTest {
            fun new() =
                RecordedNode(
                    listOf(configuration(loraRegion = LoRaConfig.RegionCode.UNSET), database(nodeInfo(GATEWAY))),
                    answer = mesh::answer,
                )
            val refused = gatewayOf(new()).connect(target, DefaultProtocolProfile.value)
            assertEquals(AppResult.Err(AppError.RegionNotSet), refused)

            val gateway = gatewayOf(new())
            val info = gateway.connect(target, DefaultProtocolProfile.value, isForSetup = true)
            assertEquals(null, assertIs<AppResult.Ok<GatewayInfo>>(info).value.contact)
            val state = assertIs<ConnectionState.SettingUp>(gateway.connectionState.value)
            assertEquals(setOf(GatewayProblem.REGION_NOT_SET), state.problems)
            val changes = ConfigChangeSet(NodeConfiguration(region = "EU_868"))
            assertEquals(AppResult.Ok(Unit), gateway.writeConfig(AdminTarget.Local, changes))
            assertEquals(AppResult.Err(AppError.NotConnected), gateway.requestPosition(COLLAR.node))
        }

    @Test
    fun `the node of the user says who it is`() =
        runTest {
            val own =
                Fixtures.luna
                    .newBuilder()
                    .apply { public_key = homeKey }
                    .build()
            val home =
                RecordedNode(listOf(configuration(), database(nodeInfo(GATEWAY) { user = own })), answer = mesh::answer)
            val info = gatewayOf(home).connect(target, DefaultProtocolProfile.value)
            assertEquals(
                NodeContact(GATEWAY.node, NodeName(own.long_name, own.short_name), PublicKey(homeKey.base64())),
                assertIs<AppResult.Ok<GatewayInfo>>(info).value.contact,
            )
        }

    /** Otherwise the user could choose one that nothing would write. */
    @Test
    fun `the SDK knows every region and every preset that the app offers`() {
        val regions = DefaultProtocolProfile.value.regions.keys
        assertEquals(
            emptySet(),
            regions -
                LoRaConfig.RegionCode.entries
                    .map { it.name }
                    .toSet(),
        )
        val presets = RadioPreset.entries.map { it.name }
        assertEquals(emptyList(), presets - ModemPreset.entries.map { it.name }.toSet())
    }

    /** The other channels of the node still work, but they do not say where it is any more. */
    @Test
    fun `the private channel takes the place of the public one`() =
        runTest {
            mesh.configs[ConfigType.LORA_CONFIG] = loraOf(LoRaConfig.RegionCode.EU_868)
            val friends = channelOf(1, "friends", "a key of sixteen".encodeUtf8())
            mesh.channels[0] = channelOf(0, "", EVERYONE, Channel.Role.PRIMARY).withPosition(bits = 13)
            mesh.channels[1] = friends.withPosition(bits = 16)
            mesh.channels[2] = channelOf(2, "admin", ByteString.EMPTY)
            val gateway = connected()
            val before = assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value
            val public = NodeChannel("LongFast", Secret(EVERYONE.toByteArray()), isPublic = true, 13)
            assertEquals(public to true, before.mainChannel to before.positionInOtherChannels)

            val private = NodeChannel("Animals", secretKey, isPublic = false, positionPrecisionBits = 32)
            val changes = NodeConfiguration(mainChannel = private, positionInOtherChannels = false)
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(changes))
            val after = assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value
            assertEquals(private to false, after.mainChannel to after.positionInOtherChannels)
            assertEquals(friends.withPosition(bits = 0), mesh.channels[1])
            assertEquals(listOf(0, 1), mesh.writes.map { (it as Channel).index })
        }

    private fun Channel.withPosition(bits: Int): Channel {
        val precision = ModuleSettings.Builder().apply { position_precision = bits }.build()
        val changed = settings!!.newBuilder().apply { module_settings = precision }.build()
        return newBuilder().apply { settings = changed }.build()
    }

    private fun intervalsOf(
        positionSec: Int,
        gpsSec: Int,
    ): Config {
        val content =
            PositionConfig
                .Builder()
                .apply {
                    position_broadcast_secs = positionSec
                    gps_update_interval = gpsSec
                    position_broadcast_smart_enabled = true
                    position_flags = 811
                }.build()
        return Config.Builder().apply { position = content }.build()
    }

    private fun reportOf(
        positionSec: Int,
        gpsSec: Int,
    ) = MeshEvent.IntervalsReported(COLLAR.node, TrackerIntervals(positionSec, gpsSec), hasSmartBroadcast = true)

    @Test
    fun `a collar says how often it works before the command ends`() =
        runTest {
            mesh.configs[ConfigType.POSITION_CONFIG] = intervalsOf(positionSec = 900, gpsSec = 120)
            val command = connected().administer(COLLAR.node, CollarOrder.ReadIntervals)
            runCurrent()
            assertEquals(listOf(CommandStatus.SENT, CommandStatus.ANSWERED), command.statuses())
            val end = events.indexOfLast { it is MeshEvent.CommandResult }
            assertEquals(reportOf(positionSec = 900, gpsSec = 120), events[end - 1])
        }

    /** The firmware has no sign, so its largest number would be negative here. */
    @Test
    fun `a collar that never says where it is`() =
        runTest {
            mesh.configs[ConfigType.POSITION_CONFIG] = intervalsOf(positionSec = UInt.MAX_VALUE.toInt(), gpsSec = 120)
            val gateway = connected()
            gateway.administer(COLLAR.node, CollarOrder.ReadIntervals)
            runCurrent()
            val expected = reportOf(positionSec = Int.MAX_VALUE, gpsSec = 120)
            assertEquals(expected, events.last { it is MeshEvent.IntervalsReported })
            val own = assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value
            assertEquals(Int.MAX_VALUE, own.positionBroadcastSec)
        }

    @Test
    fun `only the intervals of a collar change, and with one packet that it confirms`() =
        runTest {
            mesh.configs[ConfigType.POSITION_CONFIG] = intervalsOf(positionSec = 900, gpsSec = 120)
            val gateway = connected()
            val fast = TrackerIntervals(positionSec = 15, gpsSec = 5)
            val command = gateway.administer(COLLAR.node, CollarOrder.ChangeIntervals(fast))
            runCurrent()
            assertEquals(CommandStatus.ANSWERED, command.statuses().last())
            assertEquals(intervalsOf(positionSec = 15, gpsSec = 5), mesh.writes.single())
            assertEquals(reportOf(positionSec = 15, gpsSec = 5), events.last { it is MeshEvent.IntervalsReported })
            val orders = node.packets.filter { it.decoded?.portnum == PortNum.ADMIN_APP && it.to == COLLAR }
            assertEquals(listOf(true, true), orders.takeLast(2).map { it.want_ack })
            // It would restart for nothing.
            gateway.administer(COLLAR.node, CollarOrder.ChangeIntervals(fast))
            runCurrent()
            assertEquals(1, mesh.writes.size)
        }

    @Test
    fun `what somebody else has set in a collar stays, and the answer says what it is`() =
        runTest {
            mesh.configs[ConfigType.POSITION_CONFIG] = intervalsOf(positionSec = 15, gpsSec = 5)
            val written = TrackerIntervals(positionSec = 120, gpsSec = 30)
            val normal = TrackerIntervals(positionSec = 900, gpsSec = 120)
            val command = connected().administer(COLLAR.node, CollarOrder.ChangeIntervals(normal) { it == written })
            runCurrent()
            assertEquals(CommandStatus.ANSWERED, command.statuses().last())
            assertEquals(emptyList(), mesh.writes)
            assertEquals(reportOf(positionSec = 15, gpsSec = 5), events.last { it is MeshEvent.IntervalsReported })
        }

    private fun securityOf(administrators: List<PublicKey>) =
        SecurityConfig
            .Builder()
            .apply {
                public_key = "the public key of the collar".encodeUtf8()
                private_key = "the private key of the collar".encodeUtf8()
                admin_key = administrators.map { it.base64.decodeBase64()!! }
                serial_enabled = true
            }.build()

    private fun configOf(content: SecurityConfig) = Config.Builder().apply { security = content }.build()

    @Test
    fun `only the administrators of a collar change, and its keys go back as they came`() =
        runTest {
            val (mine, other) = listOf(PublicKey("bWluZQ=="), PublicKey("b3RoZXI="))
            mesh.configs[ConfigType.SECURITY_CONFIG] = configOf(securityOf(listOf(mine)))
            val gateway = connected()
            gateway.administer(COLLAR.node, CollarOrder.ReadAdministrators)
            runCurrent()
            assertEquals(MeshEvent.AdministratorsReported(COLLAR.node, setOf(mine)), events[events.lastIndex - 1])
            assertEquals(emptyList(), mesh.writes)

            val add = CollarOrder.ChangeAdministrators { AppResult.Ok(it + other) }
            val command = gateway.administer(COLLAR.node, add)
            runCurrent()
            assertEquals(CommandStatus.ANSWERED, command.statuses().last())
            assertEquals(listOf<Any>(configOf(securityOf(listOf(mine, other)))), mesh.writes)
            val told = events.last { it is MeshEvent.AdministratorsReported }
            assertEquals(MeshEvent.AdministratorsReported(COLLAR.node, setOf(mine, other)), told)

            // Somebody has already done it.
            gateway.administer(COLLAR.node, add)
            gateway.administer(
                COLLAR.node,
                CollarOrder.ChangeAdministrators { AppResult.Err(AppError.AdministratorsFull) },
            )
            runCurrent()
            assertEquals(1, mesh.writes.size)
            assertEquals(AppError.AdministratorsFull, events.filterIsInstance<MeshEvent.CommandResult>().last().error)
        }

    /** The firmware 2.8 never says it, and keeps the one that it has. */
    @Test
    fun `a collar that does not say its private key also changes its administrators`() =
        runTest {
            val (mine, other) = listOf(PublicKey("bWluZQ=="), PublicKey("b3RoZXI="))
            val hidden = securityOf(listOf(mine)).newBuilder().apply { private_key = ByteString.EMPTY }.build()
            mesh.configs[ConfigType.SECURITY_CONFIG] = configOf(hidden)
            val gateway = connected()
            gateway.administer(COLLAR.node, CollarOrder.ChangeAdministrators { AppResult.Ok(it + other) })
            runCurrent()
            val written = assertNotNull((mesh.writes.single() as Config).security)
            assertEquals(ByteString.EMPTY, written.private_key)
            assertEquals(hidden.public_key, written.public_key)
            assertEquals(2, written.admin_key.size)
        }

    @Test
    fun `a collar that does not answer an order, or that refuses it`() =
        runTest {
            val gateway = connected()
            mesh.silent += COLLAR
            val lost =
                gateway.administer(
                    COLLAR.node,
                    CollarOrder.ChangeIntervals(TrackerIntervals(positionSec = 15, gpsSec = 5)),
                )
            advanceTimeBy(Defaults.CMD_TIMEOUT_SEC.default.seconds + 1.seconds)
            assertEquals(listOf(CommandStatus.SENT, CommandStatus.EXPIRED), lost.statuses())
            mesh.silent.clear()
            val errors =
                listOf(Routing.Error.NOT_AUTHORIZED, Routing.Error.MAX_RETRANSMIT).map {
                    mesh.refusal = it
                    gateway.administer(COLLAR.node, CollarOrder.ReadIntervals)
                    runCurrent()
                    events.filterIsInstance<MeshEvent.CommandResult>().last().run { status to error }
                }
            assertEquals(
                listOf(CommandStatus.FAILED to AppError.NotAuthorized, CommandStatus.EXPIRED to null),
                errors,
            )
            assertTrue(events.none { it is MeshEvent.IntervalsReported })
            assertEquals(
                AppResult.Err(AppError.InvalidInput("node")),
                gateway.administer(GATEWAY.node, CollarOrder.ReadIntervals),
            )
        }

    @Test
    fun `without the bell the other notifications of the node go on`() =
        runTest {
            val gateway = connected()
            val before =
                ExternalNotificationConfig
                    .Builder()
                    .apply {
                        enabled = true
                        alert_message = true
                        alert_bell_buzzer = true
                    }.build()
            mesh.modules[ModuleConfigType.EXTNOTIF_CONFIG] =
                ModuleConfig.Builder().apply { external_notification = before }.build()
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(externalNotificationBell = false)))
            val after = mesh.modules.getValue(ModuleConfigType.EXTNOTIF_CONFIG).external_notification
            assertEquals(before.newBuilder().apply { alert_bell_buzzer = false }.build(), after)
        }

    @Test
    fun `a region that does not exist is not written`() =
        runTest {
            val changes = ConfigChangeSet(NodeConfiguration(region = "ATLANTIS"))
            val result = connected().writeConfig(AdminTarget.Local, changes)
            assertEquals(AppResult.Err(AppError.InvalidInput("region")), result)
            assertTrue(mesh.writes.isEmpty())
        }

    @Test
    fun `a node that does not trust the gateway, or that refuses`() =
        runTest {
            val gateway = connected()
            val errors =
                listOf(Routing.Error.NOT_AUTHORIZED, Routing.Error.NO_CHANNEL).map {
                    mesh.refusal = it
                    val changes = ConfigChangeSet(NodeConfiguration(gpsUpdateSec = 5))
                    assertIs<AppResult.Err>(gateway.writeConfig(AdminTarget.Remote(COLLAR.node), changes)).error
                }
            assertEquals(listOf(AppError.NotAuthorized, AppError.Refused("NO_CHANNEL")), errors)
        }

    @Test
    fun `a node out of range does not get the changes`() =
        runTest {
            mesh.silent += COLLAR
            val changes = ConfigChangeSet(NodeConfiguration(gpsUpdateSec = 5))
            val result = connected().writeConfig(AdminTarget.Remote(COLLAR.node), changes)
            assertEquals(AppResult.Err(AppError.Timeout("node configuration")), result)
            assertTrue(mesh.writes.isEmpty())
        }

    private fun loraOf(
        code: LoRaConfig.RegionCode,
        change: LoRaConfig.Builder.() -> Unit = {},
    ): Config {
        val content =
            LoRaConfig
                .Builder()
                .apply {
                    region = code
                    hop_limit = 5
                    use_preset = true
                    change()
                }.build()
        return Config.Builder().apply { lora = content }.build()
    }

    @Test
    fun `the Bluetooth of a collar goes off, and comes back with a PIN of its own`() =
        runTest {
            val factory =
                BluetoothConfig
                    .Builder()
                    .apply {
                        enabled = true
                        mode = PairingMode.FIXED_PIN
                        fixed_pin = 123_456
                    }.build()
            mesh.configs[ConfigType.BLUETOOTH_CONFIG] = Config.Builder().apply { bluetooth = factory }.build()
            val gateway = connected()

            suspend fun told(order: CollarOrder): BluetoothAccess {
                val command = gateway.administer(COLLAR.node, order)
                runCurrent()
                assertEquals(CommandStatus.ANSWERED, command.statuses().last())
                return events.filterIsInstance<MeshEvent.BluetoothReported>().last().access
            }
            assertEquals(BluetoothState.FACTORY_PIN, told(CollarOrder.ReadBluetooth).state)
            assertEquals(BluetoothState.OFF, told(CollarOrder.ChangeBluetooth { it.copy(isOn = false) }).state)
            val back = CollarOrder.ChangeBluetooth { it.copy(isOn = true).securedWith(NodePin("482913")) }
            assertEquals(BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, NodePin("482913")), told(back))
            val written = mesh.writes.map { (it as Config).bluetooth }
            val after = factory.newBuilder().apply { fixed_pin = 482_913 }.build()
            assertEquals(listOf(factory.newBuilder().apply { enabled = false }.build(), after), written)
            // It would restart for nothing.
            told(back)
            assertEquals(2, mesh.writes.size)
        }

    @Test
    fun `a PIN that starts with zeros keeps them, and the one of a screen is not known`() {
        fun access(
            pin: Int,
            mode: PairingMode = PairingMode.FIXED_PIN,
        ) = BluetoothConfig
            .Builder()
            .apply {
                enabled = true
                this.mode = mode
                fixed_pin = pin
            }.build()
            .access(DefaultProtocolProfile.value)
        assertEquals(NodePin("000042"), access(42).pin)
        assertEquals(BluetoothAccess(isOn = true, BluetoothLock.SCREEN_PIN), access(42, PairingMode.RANDOM_PIN))
        assertEquals(BluetoothAccess(isOn = true, BluetoothLock.NONE), access(42, PairingMode.NO_PIN))
    }
}
