package org.pawtrace.core.mesh.protocol

import org.meshtastic.sdk.RadioTransport

/** Someone who looks at what goes through a transport, without changing it. */
internal fun interface TransportTap {
    /** The same transport, but seen. */
    fun tap(transport: RadioTransport): RadioTransport
}
