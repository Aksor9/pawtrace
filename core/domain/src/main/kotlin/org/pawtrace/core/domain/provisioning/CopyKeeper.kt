package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.model.NodeNum

/**
 * Keeps the copies of the collars as the collars are, when somebody changes them by radio (RF-PRV-06). The
 * intervals stay as they were: by radio they only change for a while (SDD §9.8).
 */
public class CopyKeeper(
    private val copies: CollarCopyRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    public suspend fun run(events: Flow<MeshEvent>): Unit =
        events.collect { event ->
            when (event) {
                is MeshEvent.AdministratorsReported -> {
                    update(event.node) { it.obeying(event.keys, clock.now()) }
                }

                is MeshEvent.BluetoothReported -> {
                    update(event.node) { it.withBluetooth(event.access.isOn, clock.now()) }
                }

                else -> {
                    // Nothing that a copy has.
                }
            }
        }

    private suspend fun update(
        node: NodeNum,
        change: (CollarCopy) -> CollarCopy,
    ) {
        val result = copies.update(node, change)
        if (result is AppResult.Err) {
            logger.log(LogLevel.ERROR, "copies", "Could not store the copy of a collar: ${result.error.code}")
        }
    }
}
