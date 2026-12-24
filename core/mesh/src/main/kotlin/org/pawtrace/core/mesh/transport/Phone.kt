package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import kotlin.time.Duration

/** What the phone does to find a gateway and to reach it. */
internal interface Phone : PhoneConditions {
    /** The gateways that it hears, until [limit]. */
    fun search(
        profile: ProtocolProfile,
        limit: Duration,
    ): Flow<AppResult<List<NearbyGateway>>>

    /** Null if the app can not reach this kind of gateway yet. */
    fun transport(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): ProfileTransport?
}
