package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val nala = SubjectId("nala")
private val bimba = SubjectId("bimba")

/** An implementation whose storage needs the subjects to exist must create `nala` and `bimba` first. */
public val PositionRepositoryContract: PortContract<PositionStorage> =
    PortContract {
        case("a position is stored whole and the next collector sees it") { storage ->
            val fix =
                Samples.fix(minute = 0, subject = nala, packetId = 7).copy(
                    timeApproximate = true,
                    altitudeM = 1_650,
                    pdop = 1.8,
                    satellitesInView = 9,
                    precisionBits = 32,
                    reception = Reception(snr = 6.25f, rssi = -91, hopsAway = 1),
                    channel = ChannelRef(index = 1, hash = 42),
                )
            assertEquals(true, storage.positions.ingest(fix).assertOk())
            assertEquals(mapOf(nala to fix), storage.positions.latest.first())
        }
        case("the latest position is the most recent one, not the last to arrive") { storage ->
            val positions = storage.positions
            positions.ingest(Samples.fix(minute = 5, subject = nala)).assertOk()
            positions.ingest(Samples.fix(minute = 3, subject = nala)).assertOk()
            positions.ingest(Samples.fix(minute = 1, subject = bimba, node = NodeNum(2))).assertOk()
            positions.ingest(Samples.fix(minute = 9)).assertOk()
            val expected =
                mapOf(
                    nala to Samples.fix(minute = 5, subject = nala),
                    bimba to Samples.fix(minute = 1, subject = bimba, node = NodeNum(2)),
                )
            assertEquals(expected, positions.latest.first())
        }
        case("the track is in order and starts where it is asked") { storage ->
            listOf(4, 0, 2).forEach { storage.positions.ingest(Samples.fix(it, subject = nala)).assertOk() }
            storage.positions.ingest(Samples.fix(minute = 3, subject = bimba, node = NodeNum(2))).assertOk()
            val track = storage.positions.track(nala, since = Samples.START + 2.minutes).first()
            assertEquals(listOf(Samples.fix(2, subject = nala), Samples.fix(4, subject = nala)), track)
        }
        case("the recent positions of a node do not depend on its subject") { storage ->
            storage.positions.ingest(Samples.fix(minute = 0)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 1, subject = nala)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 2, subject = bimba)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 3, node = NodeNum(2))).assertOk()
            val recent = storage.positions.recent(Samples.NODE, limit = 2).assertOk()
            assertEquals(listOf(Samples.fix(2, subject = bimba), Samples.fix(1, subject = nala)), recent)
        }
        case("the latest position of a node does not depend on its subject") { storage ->
            val latest = storage.positions.latestOf(Samples.NODE)
            assertNull(latest.first())
            storage.positions.ingest(Samples.fix(minute = 1, subject = nala)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 2)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 0, subject = nala)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 3, node = NodeNum(2))).assertOk()
            assertEquals(Samples.fix(minute = 2), latest.first())
        }
        case("a packet that arrives twice is stored once") { storage ->
            val fix = Samples.fix(minute = 0, subject = nala, packetId = 7)
            assertEquals(true, storage.positions.ingest(fix).assertOk())
            val throughAnotherPath = fix.copy(rxTime = fix.rxTime + 1.minutes, reception = Reception(hopsAway = 3))
            assertEquals(false, storage.positions.ingest(throughAnotherPath).assertOk())
            assertEquals(true, storage.positions.ingest(fix.copy(nodeNum = NodeNum(2))).assertOk())
            assertEquals(listOf(fix), storage.positions.recent(Samples.NODE, limit = 10).assertOk())
        }
        case("without a packet ID, time and place tell duplicates") { storage ->
            val fix = Samples.fix(minute = 0, subject = nala, source = PositionSource.NODEDB)
            assertEquals(true, storage.positions.ingest(fix).assertOk())
            assertEquals(false, storage.positions.ingest(fix.copy(rxTime = fix.rxTime + 1.hours)).assertOk())
            assertEquals(true, storage.positions.ingest(fix.copy(position = LatLonE7(1, 1))).assertOk())
        }
        case("the node database does not repeat a position that arrived by radio") { storage ->
            val fix = Samples.fix(minute = 0, subject = nala, packetId = 7)
            assertEquals(true, storage.positions.ingest(fix).assertOk())
            val remembered = Samples.fix(minute = 0, subject = nala, source = PositionSource.NODEDB)
            assertEquals(false, storage.positions.ingest(remembered).assertOk())
            assertEquals(mapOf(nala to fix), storage.positions.latest.first())
        }
        case("only the last position without a subject is kept of each node") { storage ->
            val positions = storage.positions
            positions.ingest(Samples.fix(minute = 0, subject = nala)).assertOk()
            positions.ingest(Samples.fix(minute = 0, node = NodeNum(2))).assertOk()
            assertEquals(true, positions.ingest(Samples.fix(minute = 3)).assertOk())
            assertEquals(true, positions.ingest(Samples.fix(minute = 5)).assertOk())
            assertEquals(false, positions.ingest(Samples.fix(minute = 4)).assertOk())
            val expected = listOf(Samples.fix(minute = 5), Samples.fix(minute = 0, subject = nala))
            assertEquals(expected, positions.recent(Samples.NODE, limit = 10).assertOk())
            assertEquals(1, positions.recent(NodeNum(2), limit = 10).assertOk().size)
        }
        case("a position by radio updates its node") { storage ->
            val fix = Samples.fix(minute = 0).copy(reception = Reception(snr = 6.25f, rssi = -91, hopsAway = 1))
            storage.nodes.update(Node(Samples.NODE, longName = "Collar")).assertOk()
            storage.positions.ingest(fix).assertOk()
            val expected =
                Node(
                    Samples.NODE,
                    longName = "Collar",
                    lastHeardAt = fix.rxTime,
                    lastSnr = 6.25f,
                    lastRssi = -91,
                    hopsAway = 1,
                )
            assertEquals(listOf(expected), storage.nodes.nodes.first())
        }
        case("a position of the node database does not count as hearing the node") { storage ->
            storage.nodes.update(Node(Samples.NODE)).assertOk()
            storage.positions.ingest(Samples.fix(minute = 0, source = PositionSource.NODEDB)).assertOk()
            assertEquals(listOf(Node(Samples.NODE)), storage.nodes.nodes.first())
        }
        case("a position of an unknown node creates it") { storage ->
            storage.positions.ingest(Samples.fix(minute = 0, source = PositionSource.NODEDB)).assertOk()
            assertEquals(listOf(Node(Samples.NODE)), storage.nodes.nodes.first())
        }
    }
