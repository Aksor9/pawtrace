package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget

public class InMemoryGatewayRepository(
    vararg gateways: Gateway,
) : GatewayRepository {
    private val saved = MutableStateFlow(gateways.associateBy { it.id })

    override val gateways: Flow<List<Gateway>> = saved.map { all -> all.values.sortedBy { it.displayName } }

    override suspend fun save(gateway: Gateway): AppResult<Unit> {
        if (gateway.target is GatewayTarget.Simulated) return AppResult.Err(AppError.InvalidInput("target"))
        val others = saved.value - gateway.id
        saved.value =
            if (gateway.isDefault) {
                others.mapValues { it.value.copy(isDefault = false) } + (gateway.id to gateway)
            } else {
                (others + (gateway.id to gateway)).withDefault()
            }
        return DONE
    }

    override suspend fun forget(id: GatewayId): AppResult<Unit> =
        saved.delete(id, "gateway").also { saved.value = saved.value.withDefault() }

    private fun Map<GatewayId, Gateway>.withDefault(): Map<GatewayId, Gateway> {
        val first = values.minByOrNull { it.displayName }
        return if (first == null ||
            values.any { it.isDefault }
        ) {
            this
        } else {
            this + (first.id to first.copy(isDefault = true))
        }
    }
}
