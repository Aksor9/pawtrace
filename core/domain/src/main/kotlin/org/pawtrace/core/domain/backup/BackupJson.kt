package org.pawtrace.core.domain.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import org.pawtrace.core.domain.alert.StoredRule
import org.pawtrace.core.domain.alert.StoredScope
import org.pawtrace.core.domain.alert.toStored
import org.pawtrace.core.domain.map.SourceJson
import org.pawtrace.core.domain.mesh.KnownPin
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.place.GeoJson
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.sharing.ChannelJson
import org.pawtrace.core.domain.sharing.OwnedCollarJson
import org.pawtrace.core.domain.sharing.SpeciesJson
import org.pawtrace.core.domain.sharing.nodeOf
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserMarker
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** The first line of a backup (ADR-015). */
@Serializable
internal class BackupJson(
    val createdAt: String,
    val settings: Map<String, String> = emptyMap(),
    val species: List<SpeciesJson> = emptyList(),
    val animals: List<SubjectJson> = emptyList(),
    val groups: List<GroupJson> = emptyList(),
    val collars: List<CollarJson> = emptyList(),
    val ownedCollars: List<OwnedCollarJson> = emptyList(),
    val collarCopies: List<CollarCopyEntryJson> = emptyList(),
    val gateways: List<GatewayJson> = emptyList(),
    val rules: List<RuleEntryJson> = emptyList(),
    val zones: List<ZoneJson> = emptyList(),
    val markers: List<MarkerJson> = emptyList(),
    val mapSources: List<SourceJson> = emptyList(),
    val secrets: SecretsJson? = null,
    val hasHistory: Boolean = false,
) {
    fun toModel() =
        Backup(
            createdAt = Instant.parse(createdAt),
            settings = AppSettings.decode(settings),
            species = species.map { it.toModel() },
            animals = animals.map { it.toModel() },
            groups = groups.map { it.toModel() },
            collars = collars.associate { it.toModel() },
            owned = ownedCollars.map { it.toModel() },
            copies = collarCopies.map { it.toModel() },
            gateways = gateways.map { it.toModel() },
            rules = rules.map { it.toModel() },
            zones = zones.map { it.toModel() },
            markers = markers.map { it.toModel() },
            mapSources = mapSources.map { it.toModel() },
            secrets = secrets?.toModel() ?: BackupSecrets(),
            hasHistory = hasHistory,
        )

    companion object {
        fun of(content: Backup) =
            BackupJson(
                createdAt = content.createdAt.toString(),
                settings = content.settings.encode(),
                species = content.species.map(SpeciesJson::of),
                animals = content.animals.map(SubjectJson::of),
                groups = content.groups.map(GroupJson::of),
                collars = content.collars.map { (animal, node) -> CollarJson.of(animal, node) },
                ownedCollars = content.owned.map(OwnedCollarJson::of),
                collarCopies = content.copies.map(CollarCopyEntryJson::of),
                gateways = content.gateways.map(GatewayJson::of),
                rules = content.rules.map(RuleEntryJson::of),
                zones = content.zones.map(ZoneJson::of),
                markers = content.markers.map(MarkerJson::of),
                mapSources = content.mapSources.map(SourceJson::of),
                secrets = content.secrets.takeIf { it != BackupSecrets() }?.let(SecretsJson::of),
                hasHistory = content.hasHistory,
            )
    }
}

/** With one of the three ways to reach it. */
@Serializable
internal class GatewayJson(
    val id: String,
    val name: String,
    val bluetooth: String? = null,
    val tcp: TcpJson? = null,
    val usb: UsbJson? = null,
    val isDefault: Boolean = false,
    val node: String? = null,
) {
    fun toModel() =
        Gateway(
            GatewayId(id),
            name,
            requireNotNull(
                bluetooth?.let { GatewayTarget.Ble(it) }
                    ?: tcp?.let { GatewayTarget.Tcp(it.host, it.port) }
                    ?: usb?.let { GatewayTarget.Usb(it.device, it.baudRate) },
            ) { "No way to reach it" },
            isDefault,
            node?.let(::nodeOf),
        )

    companion object {
        fun of(gateway: Gateway): GatewayJson {
            val target = gateway.target
            return GatewayJson(
                gateway.id.value,
                gateway.displayName,
                (target as? GatewayTarget.Ble)?.address,
                (target as? GatewayTarget.Tcp)?.let { TcpJson(it.host, it.port) },
                (target as? GatewayTarget.Usb)?.let { UsbJson(it.deviceId, it.baudRate) },
                gateway.isDefault,
                gateway.nodeNum?.userId,
            )
        }
    }
}

@Serializable
internal class TcpJson(
    val host: String,
    val port: Int,
)

@Serializable
internal class UsbJson(
    val device: String,
    val baudRate: Int,
)

@Serializable
internal class RuleEntryJson(
    val id: String,
    val severity: Severity,
    val rule: StoredRule,
    val scope: StoredScope = StoredScope(),
    val isEnabled: Boolean = true,
    val isOutingOnly: Boolean = false,
    val cooldownMs: Long? = null,
) {
    fun toModel(): AlertRule =
        rule.toModel(
            RuleCommon(RuleId(id), severity, scope.toModel(), isEnabled, isOutingOnly, cooldownMs?.milliseconds),
        )

    companion object {
        fun of(rule: AlertRule) =
            with(rule.common) {
                val cooldownMs = cooldown?.inWholeMilliseconds
                RuleEntryJson(id.value, severity, rule.toStored(), scope.toStored(), enabled, outingOnly, cooldownMs)
            }
    }
}

@Serializable
internal class ZoneJson(
    val id: String,
    val name: String,
    /** GeoJSON. */
    val geometry: JsonObject,
    /** Only of a round one. */
    val radiusM: Double? = null,
) {
    fun toModel() = Geofence(GeofenceId(id), name, requireNotNull(GeoJson.shapeOf(geometry, radiusM)) { "Wrong zone" })

    companion object {
        fun of(zone: Geofence): ZoneJson {
            val radiusM = (zone.shape as? Geofence.Shape.Circle)?.radiusM
            return ZoneJson(zone.id.value, zone.name, GeoJson.geometryOf(zone.shape), radiusM)
        }
    }
}

@Serializable
internal class MarkerJson(
    val id: String,
    val name: String,
    val icon: String,
    val latE7: Int,
    val lonE7: Int,
) {
    fun toModel() = UserMarker(MarkerId(id), name, icon, positionOf(latE7, lonE7))

    companion object {
        fun of(marker: UserMarker) =
            with(marker) { MarkerJson(id.value, name, iconKey, position.latE7, position.lonE7) }
    }
}

@Serializable
internal class SecretsJson(
    val channel: ChannelJson? = null,
    /** The key of the user for each source, in Base64. */
    val mapKeys: Map<String, String> = emptyMap(),
    /** By the number of the node. */
    val nodePins: Map<Long, NodePinJson> = emptyMap(),
) {
    fun toModel() =
        BackupSecrets(
            channel?.toModel(),
            mapKeys.map { (id, key) -> MapSourceId(id) to Secret(Base64.decode(key)) }.toMap(),
            nodePins.map { (node, known) -> NodeNum(node) to known.toModel() }.toMap(),
        )

    companion object {
        fun of(secrets: BackupSecrets) =
            SecretsJson(
                secrets.channel?.let(ChannelJson::of),
                secrets.mapKeys.map { (id, key) -> id.value to Base64.encode(key.reveal()) }.toMap(),
                secrets.nodePins.map { (node, known) -> node.value to NodePinJson.of(known) }.toMap(),
            )
    }
}

@Serializable
internal class NodePinJson(
    val pin: String,
    /** The Bluetooth address of the node. */
    val address: String? = null,
) {
    fun toModel() = KnownPin(NodePin(pin), address)

    companion object {
        fun of(known: KnownPin) = NodePinJson(known.pin.reveal(), known.address)
    }
}

internal fun positionOf(
    latE7: Int,
    lonE7: Int,
): LatLonE7 = requireNotNull(LatLonE7.ofE7OrNull(latE7, lonE7)) { "Wrong position" }
