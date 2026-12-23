package org.pawtrace.core.model

/** How to reach a gateway. */
public sealed interface GatewayTarget {
    public data class Ble(
        public val address: String,
    ) : GatewayTarget {
        init {
            require(address.isNotBlank()) { "Blank address" }
        }
    }

    public data class Tcp(
        public val host: String,
        public val port: Int,
    ) : GatewayTarget {
        init {
            require(host.isNotBlank()) { "Blank host" }
            require(port in PORTS) { "Port out of range" }
        }
    }

    public data class Usb(
        public val deviceId: String,
        public val baudRate: Int,
    ) : GatewayTarget {
        init {
            require(deviceId.isNotBlank()) { "Blank device" }
            require(baudRate > 0) { "Speed must be positive" }
        }
    }

    public data class Simulated(
        public val scenarioId: String,
    ) : GatewayTarget {
        init {
            require(scenarioId.isNotBlank()) { "Blank scenario" }
        }
    }

    private companion object {
        val PORTS = 1..65_535
    }
}

/** A gateway saved by the user. */
public data class Gateway(
    public val id: GatewayId,
    public val displayName: String,
    public val target: GatewayTarget,
    public val isDefault: Boolean = false,
    public val nodeNum: NodeNum? = null,
) {
    init {
        require(displayName.isNotBlank()) { "Blank name" }
    }
}
