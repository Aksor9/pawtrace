package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget

/**
 * What the user wants to be connected to. It lasts as long as the process: when the app opens, it connects
 * to the default gateway (RF-CON-05).
 */
public class ConnectionChoice {
    public sealed interface Choice {
        /** The user has not said anything else. */
        public data object Default : Choice

        /** [attempt] changes when the user asks for the same gateway again, to try now and not later. */
        public data class Chosen(
            public val gateway: GatewayId,
            public val attempt: Int,
        ) : Choice

        public data object Disconnected : Choice

        /** Which of the saved ones it is, or null for none. A gateway that was forgotten counts as no choice. */
        public fun among(gateways: List<Gateway>): Gateway? {
            val default = gateways.find { it.isDefault }
            return when (this) {
                Default -> default
                Disconnected -> null
                is Chosen -> gateways.find { it.id == gateway } ?: default
            }
        }
    }

    private val mutableCurrent = MutableStateFlow<Choice>(Choice.Default)

    public val current: StateFlow<Choice> = mutableCurrent.asStateFlow()

    public fun connect(gateway: GatewayId): Unit =
        mutableCurrent.update { Choice.Chosen(gateway, attempt = ((it as? Choice.Chosen)?.attempt ?: 0) + 1) }

    /** Goes on with the [gateway] that a process that died was using, unless the user has already chosen. */
    internal fun resume(gateway: GatewayId) {
        mutableCurrent.compareAndSet(Choice.Default, Choice.Chosen(gateway, attempt = 0))
    }

    public fun disconnect() {
        mutableCurrent.value = Choice.Disconnected
    }

    private val mutableVisit = MutableStateFlow<GatewayTarget?>(null)

    /**
     * A node that the user is setting up, instead of the gateway and only for a while (UJ-02). Afterwards, the
     * app goes back to what the user had chosen.
     */
    public val visit: StateFlow<GatewayTarget?> = mutableVisit.asStateFlow()

    public fun visit(node: GatewayTarget) {
        mutableVisit.value = node
    }

    public fun endVisit() {
        mutableVisit.value = null
    }
}
