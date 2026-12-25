package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.configurable
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.IdSetting
import org.pawtrace.core.domain.settings.MemoSetting
import org.pawtrace.core.domain.settings.SettingsSchema
import org.pawtrace.core.domain.settings.UrlSetting
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import kotlin.time.Duration.Companion.days

/**
 * All that someone needs to help with a problem (RF-DIA-02), in a text that the user can read before giving it to
 * anyone. It has no keys, names or messages, and the places only if the user wants. It is in English, because it is
 * for those who work on the app.
 */
public class SupportReport(
    private val logs: SupportLogs,
    private val records: SupportRecords,
    private val mesh: MeshGateway,
    private val phone: PhoneInfo,
    private val masker: SecretMasker,
    private val clock: Clock,
) {
    public suspend fun write(withPlaces: Boolean): String {
        val nodes = records.nodes.nodes.first()
        val worn =
            records.nodes.assignments
                .first()
                .filter { it.unassignedAt == null }
                .map { it.nodeNum }
        val sections =
            listOf(
                "PawTrace report, ${clock.now()}" to about(withPlaces),
                "Node" to node(),
                "Collars" to nodes.filter { it.num in worn }.map(::describe) + "Nodes in all: ${nodes.size}",
                "Settings that are not the default" to settings(),
                "Last failure" to failure(),
                "Events" to
                    logs.events.events
                        .first()
                        .flatMap(::describe),
                "Packets" to packets(),
                "Places of the last day" to if (withPlaces) worn.flatMap { places(it) } else listOf("Left out"),
            )
        val text =
            sections.joinToString("\n") { (title, lines) ->
                "## $title\n\n" + lines.ifEmpty { listOf("None") }.joinToString("") { "$it\n" }
            }
        // The logs are masked already, but not with the keys that the app has learned since then.
        return masker.mask(text)
    }

    private fun about(withPlaces: Boolean) =
        listOf(
            "App: ${phone.app}",
            "Phone: ${phone.model}",
            "Android: ${phone.system}",
            if (withPlaces) "It says where the animals were." else "It has no places.",
        )

    private fun node(): List<String> {
        val state = mesh.connectionState.value
        val info = state.configurable
        return listOfNotNull(
            "Connection: ${state.summary()}",
            info?.let { "Node: ${it.nodeNum.userId}, ${it.hwModel}" },
        )
    }

    private suspend fun settings(): List<String> {
        val settings = records.settings.settings.first()
        val changed = settings.encode()
        return SettingsSchema.settings.filter { settings.isChanged(it) && it !is MemoSetting }.map {
            // What the user wrote can say who they are.
            val isPrivate = it is UrlSetting || it is IdSetting
            "${it.key} = ${if (isPrivate) "(changed)" else changed[it.key]}"
        }
    }

    private suspend fun failure(): List<String> =
        logs.crashes.last
            .first()
            ?.let { listOf("${it.at}, version ${it.version}", it.stackTrace) }
            .orEmpty()

    private suspend fun packets(): List<String> =
        logs.packets
            .latest(PacketFilter(), Int.MAX_VALUE)
            .first()
            .asReversed()
            .map(::describe)

    private suspend fun places(node: NodeNum): List<String> =
        records.positions
            .recentSince(node, clock.now() - 1.days)
            .getOrNull()
            .orEmpty()
            .asReversed()
            .map(::describe)
}

/** What happened. */
public class SupportLogs(
    public val events: EventLog,
    public val crashes: CrashReports,
    public val packets: PacketLog,
)

/** How things are now. */
public class SupportRecords(
    public val nodes: NodeRepository,
    public val positions: PositionRepository,
    public val settings: SettingsRepository,
)

private fun describe(node: Node): String =
    line(
        "${node.num.userId}:",
        node.hwModel,
        node.role,
        field("firmware", node.firmware),
        field("heard", node.lastHeardAt),
    )

private fun describe(event: LoggedEvent): List<String> {
    val (level, tag, message, stackTrace) = event.record
    return listOfNotNull("${event.at} $level $tag: $message", stackTrace?.trimEnd()?.prependIndent())
}

private fun describe(packet: PacketRecord): String =
    line(
        packet.at,
        packet.direction,
        packet.kind,
        field("port", packet.port),
        field("from", packet.source?.userId),
        field("to", packet.destination?.userId ?: "all"),
        field("bytes", packet.sizeBytes),
        field("snr", packet.reception.snr),
        field("rssi", packet.reception.rssi),
        field("hops", packet.reception.hopsAway),
    )

private fun describe(fix: PositionFix): String =
    line(
        fix.fixTime,
        fix.nodeNum.userId,
        "${fix.position.latitudeText}, ${fix.position.longitudeText}",
        field("altitude", fix.altitudeM),
        fix.source,
        field("received", fix.rxTime),
        field("pdop", fix.pdop),
        field("satellites", fix.satellitesInView),
        field("precision", fix.precisionBits),
    )

private fun field(
    name: String,
    value: Any?,
): String? = value?.let { "$name=$it" }

private fun line(vararg parts: Any?): String = parts.filterNotNull().joinToString(" ")
