package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogRecord
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryPacketLog
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class PacketRecorderTest {
    private val settings = InMemorySettingsRepository()
    private val written = mutableListOf<LogRecord>()
    private val logger = MaskingLogger(SecretMasker()) { written += it }

    private fun packet(number: Int) =
        PacketRecord(
            Samples.START + number.seconds,
            PacketDirection.RECEIVED,
            PacketKind.TELEMETRY,
            port = 67,
            source = NodeNum(7),
            destination = null,
            sizeBytes = number,
        )

    @Test
    fun `it keeps as many as the user wants`() =
        runTest {
            val keep = Defaults.RETENTION_PACKET_LOG_MAX.range.first
            settings.set(Defaults.RETENTION_PACKET_LOG_MAX, keep)
            val log = InMemoryPacketLog()
            PacketRecorder(log, settings, logger).run((1..keep + 5).asFlow().map(::packet))
            val kept = log.latest(PacketFilter(), Int.MAX_VALUE).first()
            assertEquals(listOf(keep, keep + 5, 6), listOf(kept.size, kept.first().sizeBytes, kept.last().sizeBytes))
            assertEquals(emptyList(), written)
        }

    @Test
    fun `it goes on after a packet that could not be stored`() =
        runTest {
            val real = InMemoryPacketLog()
            val log =
                object : PacketLog by real {
                    override suspend fun add(
                        packet: PacketRecord,
                        keep: Int,
                    ) = if (packet.sizeBytes == 1) AppResult.Err(AppError.Storage("log")) else real.add(packet, keep)
                }
            PacketRecorder(log, settings, logger).run((1..2).asFlow().map(::packet))
            assertEquals(listOf(packet(2)), log.latest(PacketFilter(), 9).first())
            assertEquals(
                listOf("Could not store a packet: ${AppError.Storage("log").code}"),
                written.map { it.message },
            )
        }
}
