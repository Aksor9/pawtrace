package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.LogRecord
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.UrlSetting
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeCrashReports
import org.pawtrace.core.testing.fake.FakeEventLog
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPacketLog
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** RF-DIA-02. */
class SupportReportTest {
    private val events = FakeEventLog()
    private val crashes = FakeCrashReports()
    private val packets = InMemoryPacketLog()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val settings = InMemorySettingsRepository()
    private val mesh = FakeMeshGateway()
    private val masker = SecretMasker()
    private val clock = FakeClock(Samples.START + 1.days)
    private val collar = NodeNum(0xA1B2C3D4)
    private val report =
        SupportReport(
            SupportLogs(events, crashes, packets),
            SupportRecords(nodes, positions, settings),
            mesh,
            PhoneInfo("0.13.0 (13, release)", "Google Pixel 7", "14 (API 34)"),
            masker,
            clock,
        )

    private suspend fun sectionsOf(withPlaces: Boolean = false): Map<String, List<String>> =
        report
            .write(withPlaces)
            .split("## ")
            .drop(1)
            .associate { section -> section.trimEnd().lines().let { it.first() to it.drop(2) } }

    private suspend fun goOut() {
        nodes.update(Node(collar, "Nala's collar", "Nala", "TRACKER_T1000_E", "TRACKER", firmware = "2.7.11"))
        nodes.update(Node(NodeNum(8), "The neighbour"))
        nodes.assign(Samples.subject("Nala").id, collar, Samples.START)
        // One too old, and another one of last night.
        listOf(Samples.START - 1.minutes, clock.now() - 9.hours).forEachIndexed { index, time ->
            val fix = Samples.fix(index, collar, Samples.subject("Nala").id, packetId = index + 1L)
            positions.ingest(fix.copy(fixTime = time, rxTime = time))
        }
    }

    @Test
    fun `it says how everything is and what happened`() =
        runTest {
            goOut()
            val gateway = GatewayInfo(NodeNum(9), "2.7.11", "HELTEC_V3")
            mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), gateway)
            settings.set(Defaults.UI_REPLAY_SPEED, 120)
            val failure = LogRecord(LogLevel.ERROR, "maps", "Not stored", "java.io.IOException: full\n\tat Maps.kt")
            events.events.value = listOf(LoggedEvent(Samples.START, failure))
            crashes.last.value = CrashReport(Samples.START, "0.12.0", "java.lang.Error\n\tat App.kt")
            packets.add(
                PacketRecord(
                    Samples.START,
                    PacketDirection.RECEIVED,
                    PacketKind.POSITION,
                    port = 3,
                    collar,
                    destination = null,
                    sizeBytes = 28,
                    Reception(-7.25f, -112, hopsAway = 1),
                ),
                keep = 9,
            )
            packets.add(
                PacketRecord(Samples.START, PacketDirection.SENT, PacketKind.ADMIN, 6, null, collar, 12),
                keep = 9,
            )
            val sections = sectionsOf()
            assertEquals(
                listOf(
                    "App: 0.13.0 (13, release)",
                    "Phone: Google Pixel 7",
                    "Android: 14 (API 34)",
                    "It has no places.",
                ),
                sections["PawTrace report, 2026-01-02T10:00:00Z"],
            )
            assertEquals(listOf("Connection: Ready, firmware 2.7.11", "Node: !00000009, HELTEC_V3"), sections["Node"])
            assertContains(sections.getValue("Collars").first(), "!a1b2c3d4: TRACKER_T1000_E TRACKER firmware=2.7.11")
            assertEquals("Nodes in all: 2", sections.getValue("Collars").last())
            assertEquals(listOf("ui.replaySpeed = 120"), sections["Settings that are not the default"])
            assertEquals(
                listOf("2026-01-01T10:00:00Z, version 0.12.0", "java.lang.Error", "\tat App.kt"),
                sections["Last failure"],
            )
            assertEquals(
                listOf(
                    "2026-01-01T10:00:00Z ERROR maps: Not stored",
                    "    java.io.IOException: full",
                    "    \tat Maps.kt",
                ),
                sections["Events"],
            )
            val heard = "port=3 from=!a1b2c3d4 to=all bytes=28 snr=-7.25 rssi=-112 hops=1"
            assertEquals(
                listOf(
                    "2026-01-01T10:00:00Z RECEIVED POSITION $heard",
                    "2026-01-01T10:00:00Z SENT ADMIN port=6 to=!a1b2c3d4 bytes=12",
                ),
                sections["Packets"],
            )
        }

    @Test
    fun `it says who and where only as much as the user wants`() =
        runTest {
            goOut()
            val address = Defaults.all.filterIsInstance<UrlSetting>().first()
            settings.set(address, "https://home.example/")
            val place = Samples.fix(1).position
            val without = report.write(withPlaces = false)
            listOf("Nala", "neighbour", place.latitudeText, "home.example").forEach { assertFalse(it in without, it) }
            assertContains(without, "${address.key} = (changed)")

            val places = sectionsOf(withPlaces = true).getValue("Places of the last day")
            assertContains(places.last(), "!a1b2c3d4 ${place.latitudeText}, ${place.longitudeText}")
            assertFalse("Nala" in report.write(withPlaces = true))
        }

    @Test
    fun `it hides a secret that the app learned after writing it down`() =
        runTest {
            val leak = LogRecord(LogLevel.WARN, "maps", "No answer from ?key=s3cr3t-key", stackTrace = null)
            events.events.value = listOf(LoggedEvent(Samples.START, leak))
            masker.register("s3cr3t-key")
            assertEquals(
                listOf("2026-01-01T10:00:00Z WARN maps: No answer from ?key=${SecretMasker.MASK}"),
                sectionsOf()["Events"],
            )
        }

    @Test
    fun `with nothing to say it says so`() =
        runTest {
            val sections = sectionsOf()
            assertEquals(listOf("Connection: Idle"), sections["Node"])
            listOf("Settings that are not the default", "Last failure", "Events", "Packets").forEach {
                assertEquals(listOf("None"), sections[it], it)
            }
            assertEquals(listOf("Left out"), sections["Places of the last day"])
        }
}
