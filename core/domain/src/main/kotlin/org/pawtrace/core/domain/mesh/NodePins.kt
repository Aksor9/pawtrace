package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import java.security.SecureRandom

/** The PIN of a node, and where the phone found it. */
public data class KnownPin(
    public val pin: NodePin,
    /** Its Bluetooth address. `null` if the phone has never reached it that way. */
    public val address: String? = null,
)

/** Keeps the PIN of each node of the user (RF-PRV-08). */
public class NodePins(
    private val secrets: SecretStore,
    private val masker: SecretMasker,
    private val profile: ProtocolProfile,
) {
    private val random = SecureRandom()

    /** `null` if this phone does not know it. */
    public suspend fun read(node: NodeNum): AppResult<KnownPin?> =
        secrets.read(nameOf(node)).map { secret ->
            secret?.revealText()?.split(SEPARATOR)?.let { KnownPin(pinOf(it.first()), it.getOrNull(1)) }
        }

    /** That of the node which has this Bluetooth [address], to pair with it without asking the user. */
    public suspend fun at(address: String): NodePin? =
        secrets.read(nameOf(address)).getOrNull()?.let { pinOf(it.revealText()) }

    /**
     * It has to be here before the node has it, or nobody could pair with the node again.
     *
     * @param target how the phone reaches it now. The address that was known stays if this one is not Bluetooth.
     */
    public suspend fun save(
        node: NodeNum,
        pin: NodePin,
        target: GatewayTarget? = null,
    ): AppResult<Unit> =
        read(node).flatMap { before ->
            save(node, KnownPin(pin, (target as? GatewayTarget.Ble)?.address ?: before?.address))
        }

    public suspend fun save(
        node: NodeNum,
        known: KnownPin,
    ): AppResult<Unit> {
        val pin = known.pin.also(::mask).reveal()
        val address = known.address
        return secrets.write(nameOf(node), Secret(listOfNotNull(pin, address).joinToString(SEPARATOR))).flatMap {
            if (address == null) AppResult.Ok(Unit) else secrets.write(nameOf(address), Secret(pin))
        }
    }

    /** The one that the phone knows, or a new one. Having it here changes nothing in the [node]. */
    public suspend fun proposalFor(node: NodeNum): AppResult<NodePin> = read(node).map { it?.pin ?: newPin() }

    /** It does not start with a zero, because the firmware keeps it as a number. */
    private fun newPin(): NodePin {
        val digits = StringBuilder()
        do {
            digits.clear().append(random.nextInt(1, BASE))
            while (digits.length < profile.factoryPin.length) digits.append(random.nextInt(BASE))
        } while (digits.toString() == profile.factoryPin)
        return NodePin(digits.toString()).also(::mask)
    }

    private fun pinOf(digits: String) = NodePin(digits).also(::mask)

    private fun mask(pin: NodePin) = masker.register(pin.reveal())

    private fun nameOf(node: NodeNum) = SecretName("node-pin-${node.value}")

    private fun nameOf(address: String) = SecretName("bluetooth-pin-${address.uppercase()}")

    private companion object {
        const val SEPARATOR = " "
        val BASE = ('0'..'9').count()
    }
}
