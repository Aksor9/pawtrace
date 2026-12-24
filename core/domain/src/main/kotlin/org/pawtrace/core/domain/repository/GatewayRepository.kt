package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget

/** Gateways that the user saved (RF-CON-05). If there is any, exactly one is the default. */
public interface GatewayRepository {
    /** Sorted by name. */
    public val gateways: Flow<List<Gateway>>

    /**
     * Adds or replaces a gateway. If it is the default, or the only one, no other one is. Fails with
     * [AppError.InvalidInput] for a [GatewayTarget.Simulated], which is never real.
     */
    public suspend fun save(gateway: Gateway): AppResult<Unit>

    /** If it was the default, the first of the rest takes its place. */
    public suspend fun forget(id: GatewayId): AppResult<Unit>
}
