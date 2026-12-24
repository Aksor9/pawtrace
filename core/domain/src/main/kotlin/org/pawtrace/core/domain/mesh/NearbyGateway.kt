package org.pawtrace.core.domain.mesh

import org.pawtrace.core.model.GatewayTarget

/** A gateway that the phone hears now (RF-CON-01). */
public data class NearbyGateway(
    public val target: GatewayTarget.Ble,
    /** What it calls itself, or null if it does not say it. */
    public val name: String?,
    /** In dBm. Closer to zero is stronger. */
    public val rssi: Int,
)
