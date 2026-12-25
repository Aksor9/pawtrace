package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults

/** Writes down the packets, as many as the user wants to keep. */
public class PacketRecorder(
    private val log: PacketLog,
    private val settings: SettingsRepository,
    private val logger: Logger,
) {
    /** Works while it is not cancelled. */
    public suspend fun run(packets: Flow<PacketRecord>): Unit =
        packets.collect { packet ->
            val result = log.add(packet, settings.settings.first()[Defaults.RETENTION_PACKET_LOG_MAX])
            if (result is AppResult.Err) {
                logger.log(
                    LogLevel.WARN,
                    TAG,
                    "Could not store a packet: ${result.error.code}",
                )
            }
        }

    private companion object {
        const val TAG = "packets"
    }
}
