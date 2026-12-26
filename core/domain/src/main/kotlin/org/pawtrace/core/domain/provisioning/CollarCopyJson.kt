package org.pawtrace.core.domain.provisioning

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

/** The copies as text, for the database. */
public object CollarCopies {
    public fun textOf(copy: CollarCopy): String = Json.encodeToString(CollarCopyJson.of(copy))

    /** What [textOf] wrote, also in another version of the app. */
    public fun read(
        node: NodeNum,
        savedAt: Instant,
        text: String,
    ): CollarCopy = Json.decodeFromString<CollarCopyJson>(text).toModel(node, savedAt)
}

/** What is not here, the collar did not say it. */
@Serializable
internal class CollarCopyJson(
    val name: String? = null,
    val shortName: String? = null,
    val administrators: List<String>? = null,
    val role: String? = null,
    val positionSec: Int? = null,
    val gpsSec: Int? = null,
    val hasSmartBroadcast: Boolean? = null,
    val positionFlags: List<String>? = null,
    val telemetrySec: Int? = null,
    val ringsWithBell: Boolean? = null,
    val isBluetoothOn: Boolean = true,
) {
    fun toModel(
        node: NodeNum,
        savedAt: Instant,
    ) = CollarCopy(
        node,
        NodeConfiguration(
            name = if (name != null && shortName != null) NodeName(name, shortName) else null,
            administrators = administrators?.map(::PublicKey)?.toSet(),
            // Another version of the app can know more of them.
            role = NodeRole.entries.find { it.name == role },
            positionBroadcastSec = positionSec,
            gpsUpdateSec = gpsSec,
            smartBroadcast = hasSmartBroadcast,
            positionFlags = positionFlags?.mapNotNull { one -> PositionFlag.entries.find { it.name == one } }?.toSet(),
            deviceTelemetrySec = telemetrySec,
            externalNotificationBell = ringsWithBell,
        ),
        isBluetoothOn,
        savedAt,
    )

    companion object {
        fun of(copy: CollarCopy) =
            with(copy.configuration) {
                CollarCopyJson(
                    name?.long,
                    name?.short,
                    administrators?.map { it.base64 },
                    role?.name,
                    positionBroadcastSec,
                    gpsUpdateSec,
                    smartBroadcast,
                    positionFlags?.map { it.name },
                    deviceTelemetrySec,
                    externalNotificationBell,
                    copy.isBluetoothOn,
                )
            }
    }
}
