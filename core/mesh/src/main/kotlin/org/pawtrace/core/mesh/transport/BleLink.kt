package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.ProtocolProfile
import kotlin.time.Duration.Companion.seconds

/**
 * A node over Bluetooth LE (RF-CON-02).
 *
 * @param key what the app knows of its PIN.
 * @param connect opens the GATT, or throws [LinkException] if it can not.
 */
internal class BleLink(
    profile: ProtocolProfile,
    private val key: PairingKey = NoPairingKey,
    connect: (GattEvents, NodePin?) -> Gatt,
) : NodeLink {
    private var pin: NodePin? = null
    private val session = GattSession(profile.gattTimeoutSec.seconds) { events -> connect(events, pin) }
    private val timeToDiscard = profile.handshakeInactivitySec.seconds

    override val isPairing: StateFlow<Boolean> = session.isPairing

    override suspend fun open() {
        pin = key.pin()
        try {
            start()
        } catch (e: LinkException) {
            if (pin != null && e.failure == LinkFailure.PAIRING_REJECTED) key.reject()
            throw e
        }
    }

    private suspend fun start() {
        session.open()
        // With a shorter one the messages arrive in pieces, but they arrive.
        session.run(GattOperation.MTU) { session.gatt.requestMtu() }
        session.run(GattOperation.SERVICES) { session.gatt.discoverServices() }
        if (!session.gatt.isNode) throw LinkException(LinkFailure.NOT_A_NODE)
        session.run(GattOperation.SUBSCRIBE) { session.gatt.subscribe() }
        discardOldMessages()
    }

    override fun messages(): Flow<ByteArray> =
        flow {
            while (true) {
                session.news.receive()
                while (true) {
                    val message = read()
                    if (message.isEmpty()) break
                    emit(message)
                }
            }
        }

    override suspend fun send(message: ByteArray) {
        session.run(GattOperation.WRITE) { session.gatt.write(message) }
        // The answer can be ready before its notification.
        session.onNews()
    }

    override suspend fun close() = session.close()

    /**
     * What is left of an earlier connection looks like the handshake of this one (SDD §9.3). If the node
     * wants a PIN and nobody has written it yet, Android asks for it in the first read at the latest.
     */
    private suspend fun discardOldMessages() {
        var old = read()
        withTimeoutOrNull(timeToDiscard) {
            while (old.isNotEmpty()) old = read()
        }
        if (old.isNotEmpty()) throw LinkException(LinkFailure.TIMEOUT)
    }

    private suspend fun read(): ByteArray = session.run(GattOperation.READ) { session.gatt.read() }
}
