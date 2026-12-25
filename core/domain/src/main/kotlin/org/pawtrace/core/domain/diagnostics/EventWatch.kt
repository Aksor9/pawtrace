package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.OutingRepository

/**
 * Writes down what a problem needs to be understood, besides the errors: how the connection goes, what happens to
 * the orders and when there is an outing. Without names, addresses or places.
 */
public class EventWatch(
    private val mesh: MeshGateway,
    private val outings: OutingRepository,
    private val logger: Logger,
) {
    /** Works while it is not cancelled. */
    public suspend fun run(): Unit =
        coroutineScope {
            launch {
                mesh.connectionState
                    .map { it.summary() }
                    .distinctUntilChanged()
                    .collect { write("connection", it) }
            }
            launch { mesh.events.filterIsInstance<MeshEvent.CommandResult>().collect(::write) }
            launch {
                outings.active
                    .map { it != null }
                    .distinctUntilChanged()
                    .collect { write("outing", if (it) "In progress" else "None") }
            }
        }

    private fun write(result: MeshEvent.CommandResult) {
        val (id, node) = result.command
        val error = result.error?.let { " (${it.code})" }.orEmpty()
        write("command", "${id.value} to ${node.userId}: ${result.status}$error")
    }

    private fun write(
        tag: String,
        message: String,
    ) = logger.log(LogLevel.INFO, tag, message)
}

/** The same in every build, unlike the name of a class. */
internal fun ConnectionState.summary(): String =
    when (this) {
        is ConnectionState.Idle -> "Idle"
        is ConnectionState.Scanning -> "Scanning"
        is ConnectionState.Connecting -> "Connecting"
        is ConnectionState.Bonding -> "Pairing"
        is ConnectionState.Handshaking -> "Handshake"
        is ConnectionState.Ready -> "Ready, firmware ${gateway.firmware}"
        is ConnectionState.Incompatible -> "Incompatible: ${problems.joinToString()}"
        is ConnectionState.SettingUp -> "Setting up"
        is ConnectionState.Reconnecting -> "Waiting to reconnect, attempt $attempt"
        is ConnectionState.Disconnecting -> "Disconnecting"
        is ConnectionState.Failed -> "Failed: $cause"
    }
