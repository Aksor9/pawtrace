package org.pawtrace.core.domain.mesh

import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.Secret

/** What a node asks before it pairs with a phone. Its text form never shows it. */
public class NodePin(
    digits: String,
) {
    private val secret = Secret(digits)

    init {
        require(digits.isNotEmpty() && digits.all { it in '0'..'9' }) { "Not a PIN" }
    }

    public fun reveal(): String = secret.revealText()

    override fun equals(other: Any?): Boolean = other is NodePin && secret == other.secret

    override fun hashCode(): Int = secret.hashCode()

    override fun toString(): String = "NodePin(•••)"
}

/** What a node asks to whoever wants to pair with it. */
public enum class BluetoothLock {
    /** Nothing: anyone who is near can change it. */
    NONE,

    /** The PIN of all the new nodes, which is in their documentation. */
    FACTORY_PIN,

    /** Always the same PIN, which is not that of the factory. */
    OWN_PIN,

    /** One that it shows on its screen, and that is another one each time. */
    SCREEN_PIN,
}

/** How the Bluetooth of a node is, in one word. */
public enum class BluetoothState {
    OFF,
    NO_PIN,
    FACTORY_PIN,
    OWN_PIN,
    SCREEN_PIN,
    ;

    /** Whoever comes near can connect, read the key of the channel and change the node (REV-10). */
    public val isOpen: Boolean get() = this == NO_PIN || this == FACTORY_PIN
}

/** Who can connect to a node by Bluetooth (RF-PRV-08). */
public data class BluetoothAccess(
    public val isOn: Boolean,
    public val lock: BluetoothLock,
    /** The one that it always asks for. `null` if it has none. */
    public val pin: NodePin? = null,
) {
    public val state: BluetoothState
        get() =
            when {
                !isOn -> BluetoothState.OFF
                lock == BluetoothLock.NONE -> BluetoothState.NO_PIN
                lock == BluetoothLock.FACTORY_PIN -> BluetoothState.FACTORY_PIN
                lock == BluetoothLock.OWN_PIN -> BluetoothState.OWN_PIN
                else -> BluetoothState.SCREEN_PIN
            }

    /** Whether nobody else can pair with it, now or when its Bluetooth is on. */
    public val isSafe: Boolean get() = lock == BluetoothLock.OWN_PIN || lock == BluetoothLock.SCREEN_PIN

    /** The same, but asking for the [own] PIN if anyone could pair with it. */
    public fun securedWith(own: NodePin): BluetoothAccess =
        if (isSafe) this else copy(lock = BluetoothLock.OWN_PIN, pin = own)

    public companion object {
        /** With a [pin] that never changes. */
        public fun fixed(
            isOn: Boolean,
            pin: NodePin,
            profile: ProtocolProfile,
        ): BluetoothAccess {
            val isFactory = pin.reveal() == profile.factoryPin
            return BluetoothAccess(isOn, if (isFactory) BluetoothLock.FACTORY_PIN else BluetoothLock.OWN_PIN, pin)
        }
    }
}
