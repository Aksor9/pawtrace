package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketLog
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

private const val MANY = 100
private val collar = NodeNum(0xFFFF_FFFE)
private val stranger = NodeNum(8)

private fun position(second: Int) =
    PacketRecord(
        Samples.START + second.seconds,
        PacketDirection.RECEIVED,
        PacketKind.POSITION,
        port = 3,
        source = collar,
        destination = null,
        sizeBytes = 30,
        Reception(snr = -7.25f, rssi = -110, hopsAway = 1),
    )

private val request =
    PacketRecord(Samples.START, PacketDirection.SENT, PacketKind.POSITION, port = 3, null, collar, sizeBytes = 4)

private val foreign =
    PacketRecord(Samples.START, PacketDirection.RECEIVED, PacketKind.ENCRYPTED, port = null, stranger, null, 51)

public val PacketLogContract: PortContract<PacketLog> =
    PortContract {
        case("the newest ones come first, with everything that was written down") { log ->
            // The clock of the phone can go back.
            val packets = listOf(position(9), request, foreign, position(4))
            packets.forEach { log.add(it, MANY).assertOk() }
            assertEquals(packets.reversed(), log.latest(PacketFilter(), MANY).first())
            assertEquals(listOf(position(4), foreign), log.latest(PacketFilter(), limit = 2).first())
        }
        case("each filter leaves only what matches") { log ->
            listOf(position(1), request, foreign).forEach { log.add(it, MANY).assertOk() }

            suspend fun found(filter: PacketFilter) = log.latest(filter, MANY).first()
            assertEquals(listOf(request), found(PacketFilter(PacketDirection.SENT)))
            assertEquals(listOf(foreign), found(PacketFilter(kind = PacketKind.ENCRYPTED)))
            assertEquals(listOf(request, position(1)), found(PacketFilter(node = collar)), "From it and to it")
            assertEquals(listOf(position(1)), found(PacketFilter(PacketDirection.RECEIVED, PacketKind.POSITION)))
            assertEquals(emptyList(), found(PacketFilter(PacketDirection.SENT, node = stranger)))
        }
        case("the oldest ones make room for the others") { log ->
            repeat(5) { log.add(position(it), keep = 3).assertOk() }
            assertEquals(listOf(4, 3, 2).map(::position), log.latest(PacketFilter(), MANY).first())
        }
    }
