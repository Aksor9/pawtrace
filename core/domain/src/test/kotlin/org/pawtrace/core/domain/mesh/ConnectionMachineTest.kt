package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionInput.Blocked
import org.pawtrace.core.domain.mesh.ConnectionInput.Connect
import org.pawtrace.core.domain.mesh.ConnectionInput.Corrected
import org.pawtrace.core.domain.mesh.ConnectionInput.Disconnect
import org.pawtrace.core.domain.mesh.ConnectionInput.Disconnected
import org.pawtrace.core.domain.mesh.ConnectionInput.HandshakeDone
import org.pawtrace.core.domain.mesh.ConnectionInput.LinkLost
import org.pawtrace.core.domain.mesh.ConnectionInput.LinkOpened
import org.pawtrace.core.domain.mesh.ConnectionInput.Paired
import org.pawtrace.core.domain.mesh.ConnectionInput.PinRequested
import org.pawtrace.core.domain.mesh.ConnectionInput.Search
import org.pawtrace.core.domain.mesh.ConnectionInput.SearchEnded
import org.pawtrace.core.domain.mesh.ConnectionInput.Solved
import org.pawtrace.core.domain.mesh.ConnectionInput.WaitElapsed
import org.pawtrace.core.domain.mesh.ConnectionState.Bonding
import org.pawtrace.core.domain.mesh.ConnectionState.Connecting
import org.pawtrace.core.domain.mesh.ConnectionState.Disconnecting
import org.pawtrace.core.domain.mesh.ConnectionState.Failed
import org.pawtrace.core.domain.mesh.ConnectionState.Handshaking
import org.pawtrace.core.domain.mesh.ConnectionState.Idle
import org.pawtrace.core.domain.mesh.ConnectionState.Incompatible
import org.pawtrace.core.domain.mesh.ConnectionState.Ready
import org.pawtrace.core.domain.mesh.ConnectionState.Reconnecting
import org.pawtrace.core.domain.mesh.ConnectionState.Scanning
import org.pawtrace.core.domain.mesh.ConnectionState.SettingUp
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import kotlin.test.Test
import kotlin.test.assertEquals

class ConnectionMachineTest {
    private val target = GatewayTarget.Ble("24:6F:28:AA:BB:CC")
    private val info = GatewayInfo(NodeNum(1), "2.7.15")
    private val region = setOf(GatewayProblem.REGION_NOT_SET)
    private val forSetup = HandshakeDone(info, region, isForSetup = true)
    private val off = ConnectionFailure.BLUETOOTH_OFF
    private val wrongPin = ConnectionFailure.WRONG_PIN

    /** Two attempts have failed before, to see that they are not forgotten on the way. */
    private val connecting = Connecting(target, failures = 2)
    private val bonding = Bonding(target, failures = 2)
    private val handshaking = Handshaking(target, failures = 2)
    private val ready = Ready(target, info)
    private val incompatible = Incompatible(target, info, region)
    private val settingUp = SettingUp(target, info, region)
    private val waiting = Reconnecting(target, attempt = 3)

    /** The diagram of SDD §11.1. What is not here is ignored. */
    private val diagram: Map<Pair<ConnectionState, ConnectionInput>, ConnectionState> =
        mapOf(
            (Idle to Search) to Scanning,
            (Idle to Connect(target)) to Connecting(target),
            (Idle to Blocked(off)) to Failed(off),
            (Idle to Blocked(wrongPin)) to Failed(wrongPin),
            (Scanning to SearchEnded) to Idle,
            (Scanning to Disconnect) to Idle,
            (Scanning to Connect(target)) to Connecting(target),
            (Scanning to Blocked(off)) to Failed(off),
            (Scanning to Blocked(wrongPin)) to Failed(wrongPin),
            (connecting to PinRequested) to bonding,
            (connecting to LinkOpened) to handshaking,
            (connecting to LinkLost) to waiting,
            (connecting to Blocked(off)) to Failed(off),
            (connecting to Blocked(wrongPin)) to Failed(wrongPin),
            (connecting to Disconnect) to Disconnecting,
            (bonding to Paired) to connecting,
            (bonding to LinkLost) to waiting,
            (bonding to Blocked(off)) to Failed(off),
            (bonding to Blocked(wrongPin)) to Failed(wrongPin),
            (bonding to Disconnect) to Disconnecting,
            (handshaking to HandshakeDone(info)) to ready,
            (handshaking to HandshakeDone(info, region)) to incompatible,
            (handshaking to forSetup) to settingUp,
            (handshaking to LinkLost) to waiting,
            (handshaking to Blocked(off)) to Failed(off),
            (handshaking to Blocked(wrongPin)) to Failed(wrongPin),
            (handshaking to Disconnect) to Disconnecting,
            (incompatible to Corrected) to Handshaking(target),
            (incompatible to LinkLost) to Reconnecting(target, attempt = 1),
            (incompatible to Blocked(off)) to Failed(off),
            (incompatible to Blocked(wrongPin)) to Failed(wrongPin),
            (incompatible to Disconnect) to Idle,
            (ready to LinkLost) to Reconnecting(target, attempt = 1),
            (ready to Blocked(off)) to Failed(off),
            (ready to Blocked(wrongPin)) to Failed(wrongPin),
            (ready to Disconnect) to Disconnecting,
            (settingUp to LinkLost) to Reconnecting(target, attempt = 1),
            (settingUp to Blocked(off)) to Failed(off),
            (settingUp to Blocked(wrongPin)) to Failed(wrongPin),
            (settingUp to Disconnect) to Disconnecting,
            (waiting to WaitElapsed) to Connecting(target, failures = 3),
            (waiting to Blocked(off)) to Failed(off),
            (waiting to Blocked(wrongPin)) to Failed(wrongPin),
            (waiting to Disconnect) to Idle,
            (Disconnecting to Disconnected) to Idle,
            (Failed(off) to Solved) to Idle,
            (Failed(off) to Disconnect) to Idle,
        )

    private val states =
        listOf(
            Idle,
            Scanning,
            connecting,
            bonding,
            handshaking,
            ready,
            incompatible,
            settingUp,
            waiting,
            Disconnecting,
            Failed(off),
        )

    private val inputs =
        listOf(
            Search,
            SearchEnded,
            Connect(target),
            PinRequested,
            Paired,
            LinkOpened,
            HandshakeDone(info),
            HandshakeDone(info, region),
            forSetup,
            Corrected,
            LinkLost,
            Blocked(off),
            Blocked(wrongPin),
            Solved,
            WaitElapsed,
            Disconnect,
            Disconnected,
        )

    private val log = mutableListOf<String>()
    private val machine =
        ConnectionMachine(
            object : Logger {
                override fun log(
                    level: LogLevel,
                    tag: String,
                    message: String,
                    throwable: Throwable?,
                ) {
                    log += message
                }
            },
        )

    private fun move(vararg inputs: ConnectionInput): ConnectionState {
        inputs.forEach(machine::on)
        return machine.state.value
    }

    @Test
    fun `each state accepts what the diagram says and nothing else`() {
        val real =
            states
                .flatMap { state -> inputs.map { state to it } }
                .mapNotNull { (state, input) -> state.after(input)?.let { (state to input) to it } }
        assertEquals(diagram, real.toMap())
    }

    @Test
    fun `what makes no sense is ignored and logged without saying where the gateway is`() {
        move(Connect(target))
        assertEquals(emptyList(), log)
        assertEquals(Connecting(target), move(Search, HandshakeDone(info)))
        assertEquals(listOf("Ignored Search in Connecting", "Ignored HandshakeDone in Connecting"), log)
    }

    @Test
    fun `it counts the attempts that failed until one works`() {
        assertEquals(Reconnecting(target, attempt = 1), move(Connect(target), LinkLost))
        assertEquals(Reconnecting(target, attempt = 2), move(WaitElapsed, LinkOpened, LinkLost))
        assertEquals(Reconnecting(target, attempt = 3), move(WaitElapsed, PinRequested, Paired, LinkLost))
        assertEquals(Ready(target, info), move(WaitElapsed, LinkOpened, HandshakeDone(info)))
        assertEquals(Reconnecting(target, attempt = 1), move(LinkLost))
    }

    @Test
    fun `everything that needs the user has its own explanation`() {
        val errors = ConnectionFailure.entries.map { it.error } + GatewayProblem.REGION_NOT_SET.error
        assertEquals(errors.size, errors.map { it.code }.toSet().size)
    }
}
