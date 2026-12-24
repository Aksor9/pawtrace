package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.model.GatewayTarget

/** What the phone needs to reach a gateway. */
internal fun interface PhoneConditions {
    /** What the user has to solve in the phone before reaching [target], or null. It never ends. */
    fun blocker(target: GatewayTarget): Flow<ConnectionFailure?>
}
