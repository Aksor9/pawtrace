package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.configurable
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How a write goes on. */
public sealed interface SetupStep {
    public data object Writing : SetupStep

    /** The node may have a part of the changes until it restarts or they are written again. */
    public data class NotWritten(
        public val error: AppError,
    ) : SetupStep

    /** The changes are saved. The node restarts to use them, and the app connects again by itself. */
    public data object Restarting : SetupStep

    /** What the node has after it restarted, which is not always what it accepted (SDD §9.8). */
    public data class Checked(
        public val snapshot: NodeSnapshot,
    ) : SetupStep

    /** The changes are saved, but the node did not answer when the app wanted to look at them. */
    public data class Unchecked(
        public val error: AppError,
    ) : SetupStep
}

/** Reads and changes the configuration of the node that is connected to the phone (RF-PRV-02). */
public class NodeSetup(
    private val gateway: MeshGateway,
    private val hardware: HardwareRegistry,
    private val profile: ProtocolProfile,
) {
    public suspend fun read(): AppResult<NodeSnapshot> {
        val node = gateway.connectionState.value.configurable ?: return AppResult.Err(AppError.NotConnected)
        return gateway.readLocalConfig().flatMap { configuration ->
            hardware.capabilitiesOf(node.hwModel).map { NodeSnapshot(node, configuration, it) }
        }
    }

    /**
     * Writes all the [values] in one transaction, and looks at what the node has after it restarts. Whoever
     * stops listening does not stop a write that has started.
     *
     * @param patience how long to wait for the restart.
     */
    public fun write(
        values: NodeConfiguration,
        patience: Duration = Duration.INFINITE,
    ): Flow<SetupStep> =
        flow {
            val node =
                gateway.connectionState.value.configurable
                    ?.nodeNum
            emit(SetupStep.Writing)
            val result =
                withContext(NonCancellable) { gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(values)) }
            when (result) {
                is AppResult.Err -> {
                    emit(SetupStep.NotWritten(result.error))
                }

                is AppResult.Ok -> {
                    emit(SetupStep.Restarting)
                    val isBack = withTimeoutOrNull(patience) { awaitRestart(node) } != null
                    emit(if (isBack) check() else SetupStep.Unchecked(AppError.Timeout("restart")))
                }
            }
        }

    /** What the node has now, for when it did not answer after a write. */
    public suspend fun check(): SetupStep =
        when (val now = read()) {
            is AppResult.Err -> SetupStep.Unchecked(now.error)
            is AppResult.Ok -> SetupStep.Checked(now.value)
        }

    /** The connection can last a little more than the write, and what the node says then proves nothing. */
    private suspend fun awaitRestart(node: NodeNum?) {
        withTimeoutOrNull(profile.restartWithinSec.seconds) {
            gateway.connectionState.first { it.configurable == null }
        }
        gateway.connectionState.first { it.configurable?.nodeNum == node }
    }
}
