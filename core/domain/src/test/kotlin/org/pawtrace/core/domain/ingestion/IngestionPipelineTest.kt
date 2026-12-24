package org.pawtrace.core.domain.ingestion

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.freshness.FreshnessCalculator
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.IgnoredReason
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val NALA = SubjectId("nala")
private val BIMBA = SubjectId("bimba")
private val ELSEWHERE = LatLonE7.ofDegrees(42.64, 0.66)

class IngestionPipelineTest {
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val telemetry = InMemoryTelemetryRepository()
    private val outings = InMemoryOutingRepository()
    private val settings = InMemorySettingsRepository()
    private val logged = mutableListOf<String>()
    private var groupChannel: Int? = null
    private val pipeline = pipeline(positions)

    private fun pipeline(positions: PositionRepository) =
        IngestionPipeline(
            positions,
            nodes,
            telemetry,
            PositionAttribution(nodes, outings) { groupChannel },
            settings,
            MaskingLogger(SecretMasker()) { logged += it.message },
        )

    private suspend fun nalaWearsTheCollar() {
        nodes.update(Node(Samples.NODE))
        nodes.assign(NALA, Samples.NODE, Samples.START - 10.days)
    }

    private suspend fun receive(vararg fixes: PositionFix) =
        pipeline.run(fixes.map { MeshEvent.PositionReceived(it) }.asFlow())

    private suspend fun stored() =
        positions
            .recent(Samples.NODE, limit = 100)
            .getOrNull()
            .orEmpty()
            .reversed()

    private fun count(outcome: PositionOutcome) = pipeline.statistics.value.positions[outcome] ?: 0

    private fun radio(
        minute: Int,
        packetId: Long = minute + 1L,
    ) = Samples.fix(minute, packetId = packetId)

    private fun remembered(minute: Int) = Samples.fix(minute, source = PositionSource.NODEDB)

    @Test
    fun `a position belongs to the subject that wears the collar`() =
        runTest {
            nalaWearsTheCollar()
            receive(radio(0))
            assertEquals(mapOf(NALA to radio(0).copy(subjectId = NALA)), positions.latest.first())
            assertEquals(1, count(PositionOutcome.STORED))
        }

    @Test
    fun `of a node that nobody wears only the last position is stored`() =
        runTest {
            receive(radio(0), radio(1))
            assertEquals(listOf(radio(1)), stored())
            assertEquals(2, count(PositionOutcome.STORED))
        }

    @Test
    fun `a position belongs to the active outing only if its subject takes part since before`() =
        runTest {
            nalaWearsTheCollar()
            nodes.assign(BIMBA, NodeNum(2), Samples.START - 1.days)
            val outing = Outing(OutingId("o"), "Morning", Samples.START + 1.minutes, subjects = setOf(NALA))
            outings.start(outing)
            receive(radio(0), radio(1), radio(2).copy(nodeNum = NodeNum(2)))
            assertEquals(listOf(null, OutingId("o")), stored().map { it.outingId })
            assertEquals(null, positions.latest.first()[BIMBA]?.outingId)
        }

    @Test
    fun `coordinates at zero are discarded`() =
        runTest {
            receive(radio(0).copy(position = LatLonE7(0, 0)))
            assertEquals(emptyList(), stored())
            assertEquals(1, count(PositionOutcome.INVALID))
        }

    @Test
    fun `a wrong clock is replaced by the reception, and a small error is not`() =
        runTest {
            nalaWearsTheCollar()
            val rxTime = Samples.START
            val times = { fix: PositionFix -> Triple(fix.fixTime, fix.rxTime, fix.timeApproximate) }
            receive(
                radio(0, packetId = 1).copy(fixTime = rxTime - 11.minutes),
                radio(0, packetId = 2).copy(fixTime = rxTime + 11.minutes),
                radio(0, packetId = 3).copy(fixTime = rxTime - 10.minutes),
                radio(0, packetId = 4).copy(fixTime = rxTime + 10.minutes),
                radio(0, packetId = 5).copy(timeApproximate = true),
            )
            val byPacket = stored().associate { it.packetId to times(it) }
            assertEquals(Triple(rxTime, rxTime, true), byPacket[1])
            assertEquals(Triple(rxTime, rxTime, true), byPacket[2])
            assertEquals(Triple(rxTime - 10.minutes, rxTime, false), byPacket[3])
            assertEquals(Triple(rxTime, rxTime, false), byPacket[4], "Never newer than its reception")
            assertEquals(Triple(rxTime, rxTime, true), byPacket[5])
        }

    @Test
    fun `copies are stored once, and a shorter path improves the metrics of the node`() =
        runTest {
            val relayed = radio(0).copy(reception = Reception(snr = -8f, rssi = -110, hopsAway = 2))
            val direct = relayed.copy(rxTime = relayed.rxTime + 2.seconds, reception = Reception(5f, -80, 0))
            val far = relayed.copy(rxTime = relayed.rxTime + 3.seconds, reception = Reception(-9f, -112, 3))
            receive(relayed, direct, far)
            assertEquals(listOf(relayed), stored())
            assertEquals(2, count(PositionOutcome.DUPLICATE))
            assertEquals(
                0,
                nodes.nodes
                    .first()
                    .single()
                    .hopsAway,
            )
        }

    @Test
    fun `the database finds the copies that arrive after the window`() =
        runTest {
            receive(radio(0), radio(0).copy(rxTime = Samples.START + 9.minutes))
            assertEquals(1, stored().size)
            assertEquals(1, count(PositionOutcome.DUPLICATE))
        }

    @Test
    fun `positions of other channels do not belong to the subject`() =
        runTest {
            nalaWearsTheCollar()
            groupChannel = 42
            receive(
                radio(0).copy(channel = ChannelRef(1, hash = 42)),
                radio(1).copy(channel = ChannelRef(0, hash = 8)),
                radio(2).copy(channel = ChannelRef(0)),
            )
            assertEquals(listOf(NALA, null, NALA), stored().map { it.subjectId })
            assertEquals(1, count(PositionOutcome.FOREIGN_CHANNEL))
        }

    @Test
    fun `a lost animal does not look live after a reconnection`() =
        runTest {
            nalaWearsTheCollar()
            receive(radio(0))
            val now = Samples.START + 120.minutes
            // The gateway heard it 5 minutes after the phone did.
            receive(remembered(5).copy(position = ELSEWHERE, rxTime = now))

            val latest = positions.latest.first().getValue(NALA)
            assertEquals(ELSEWHERE to Samples.START + 5.minutes, latest.position to latest.fixTime)
            assertEquals(
                Samples.START,
                nodes.nodes
                    .first()
                    .single()
                    .lastHeardAt,
                "It was not heard now",
            )
            val thresholds = FreshnessThresholds(live = 90.seconds, stale = 5.minutes, lost = 15.minutes)
            assertEquals(Freshness.STALE, FreshnessCalculator.compute(latest, thresholds, now))
        }

    @Test
    fun `the node database adds nothing if the position is already known`() =
        runTest {
            nalaWearsTheCollar()
            val wrongClock = radio(0).copy(fixTime = Samples.START - 1.days)
            receive(radio(-9), wrongClock)
            // The gateway keeps the time of the node, right or wrong.
            receive(remembered(-9).copy(rxTime = Samples.START), remembered(0).copy(fixTime = wrongClock.fixTime))
            assertEquals(listOf(PositionSource.RADIO, PositionSource.RADIO), stored().map { it.source })
            assertEquals(2, count(PositionOutcome.DUPLICATE))
        }

    @Test
    fun `an old position without a possible time is discarded`() =
        runTest {
            val unknown = remembered(0).copy(fixTime = Instant.fromEpochSeconds(0))
            receive(unknown, remembered(5).copy(rxTime = Samples.START))
            assertEquals(emptyList(), stored())
            assertEquals(2, count(PositionOutcome.INVALID))
        }

    @Test
    fun `an old position belongs to whoever wore the collar then`() =
        runTest {
            nalaWearsTheCollar()
            nodes.assign(BIMBA, Samples.NODE, Samples.START)
            val now = Samples.START + 1.minutes
            receive(
                remembered(0).copy(rxTime = now, position = ELSEWHERE),
                remembered(-1).copy(rxTime = now),
                remembered(0).copy(rxTime = now, fixTime = Samples.START - 20.days, position = LatLonE7(1, 1)),
            )
            assertEquals(listOf(null, NALA, BIMBA), stored().map { it.subjectId })
        }

    @Test
    fun `telemetry is stored and updates the battery of the node`() =
        runTest {
            val report = Telemetry(Samples.NODE, Samples.START, batteryPct = 80)
            pipeline.run(listOf(MeshEvent.TelemetryReceived(report)).asFlow())
            assertEquals(mapOf(Samples.NODE to report), telemetry.latest.first())
            assertEquals(
                80 to Samples.START,
                nodes.nodes
                    .first()
                    .single()
                    .run { batteryPct to lastHeardAt },
            )
        }

    @Test
    fun `nodes are updated, what is not used is counted and commands are for others`() =
        runTest {
            val command = CommandHandle(CommandId(1), Samples.NODE)
            val events =
                listOf(
                    MeshEvent.NodeUpdated(Node(Samples.NODE, longName = "Collar")),
                    MeshEvent.PacketIgnored(IgnoredReason.ENCRYPTED),
                    MeshEvent.PacketIgnored(IgnoredReason.ENCRYPTED),
                    MeshEvent.PacketIgnored(IgnoredReason.MALFORMED),
                    MeshEvent.CommandResult(command, CommandStatus.ANSWERED),
                )
            pipeline.run(events.asFlow())
            assertEquals(listOf(Node(Samples.NODE, longName = "Collar")), nodes.nodes.first())
            val expected = mapOf(IgnoredReason.ENCRYPTED to 2L, IgnoredReason.MALFORMED to 1L)
            assertEquals(IngestionStatistics(ignored = expected), pipeline.statistics.value)
        }

    /** Fails the first [failures] times. */
    private inner class Unreliable(
        private var failures: Int,
    ) : PositionRepository by positions {
        override suspend fun ingest(fix: PositionFix): AppResult<Boolean> =
            if (failures-- > 0) AppResult.Err(AppError.Storage("test")) else positions.ingest(fix)
    }

    @Test
    fun `a failure is retried once`() =
        runTest {
            val pipeline = pipeline(Unreliable(failures = 1))
            pipeline.run(listOf(MeshEvent.PositionReceived(radio(0))).asFlow())
            assertEquals(listOf(radio(0)), stored())
            assertEquals(emptyList(), logged)
        }

    @Test
    fun `after a failure another copy of the packet can still be stored`() =
        runTest {
            val pipeline = pipeline(Unreliable(failures = 2))
            val copies = listOf(radio(0), radio(0).copy(rxTime = Samples.START + 1.seconds))
            pipeline.run(copies.map { MeshEvent.PositionReceived(it) }.asFlow())
            assertEquals(1, stored().size)
            assertEquals(
                mapOf(PositionOutcome.FAILED to 1L, PositionOutcome.STORED to 1L),
                pipeline.statistics.value.positions,
            )
            assertEquals(listOf("Could not store a position: STO-001"), logged)
        }
}
