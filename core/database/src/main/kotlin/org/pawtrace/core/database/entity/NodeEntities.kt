package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.provisioning.CollarCopies
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.Telemetry
import kotlin.time.Instant

@Entity(tableName = "node")
internal data class NodeEntity(
    @PrimaryKey val nodeNum: Long,
    val longName: String?,
    val shortName: String?,
    val hwModel: String?,
    val role: String?,
    val publicKey: String?,
    val firmware: String?,
    val lastHeardAt: Instant?,
    val lastSnr: Float?,
    val lastRssi: Int?,
    val hopsAway: Int?,
    val batteryPct: Int?,
    val hidden: Boolean,
) {
    fun toModel() =
        Node(
            num = NodeNum(nodeNum),
            longName = longName,
            shortName = shortName,
            hwModel = hwModel,
            role = role,
            publicKey = publicKey?.let(::PublicKey),
            firmware = firmware,
            lastHeardAt = lastHeardAt,
            lastSnr = lastSnr,
            lastRssi = lastRssi,
            hopsAway = hopsAway,
            batteryPct = batteryPct,
            hidden = hidden,
        )
}

internal fun Node.toEntity() =
    NodeEntity(
        nodeNum = num.value,
        longName = longName,
        shortName = shortName,
        hwModel = hwModel,
        role = role,
        publicKey = publicKey?.base64,
        firmware = firmware,
        lastHeardAt = lastHeardAt,
        lastSnr = lastSnr,
        lastRssi = lastRssi,
        hopsAway = hopsAway,
        batteryPct = batteryPct,
        hidden = hidden,
    )

/** What whoever set up a collar says about it. */
@Entity(
    tableName = "owned_collar",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class OwnedCollarEntity(
    @PrimaryKey val nodeNum: Long,
    val ownerNum: Long,
    val ownerName: String,
    val ownerShortName: String,
    val ownerKey: String,
    val positionSecs: Int,
    val gpsSecs: Int,
    val setUpAt: Instant,
) {
    fun toModel() =
        OwnedCollar(
            NodeNum(nodeNum),
            NodeContact(NodeNum(ownerNum), NodeName(ownerName, ownerShortName), PublicKey(ownerKey)),
            TrackerIntervals(positionSecs, gpsSecs),
            setUpAt,
        )
}

internal fun OwnedCollar.toEntity() =
    OwnedCollarEntity(
        nodeNum = node.value,
        ownerNum = owner.node.value,
        ownerName = owner.name.long,
        ownerShortName = owner.name.short,
        ownerKey = owner.publicKey.base64,
        positionSecs = intervals.positionSec,
        gpsSecs = intervals.gpsSec,
        setUpAt = setUpAt,
    )

/** The gateways that a collar obeys, as it said the last time. */
@Entity(
    tableName = "collar_administrators",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class CollarAdministratorsEntity(
    @PrimaryKey val nodeNum: Long,
    /** In Base64, with a space between them. */
    val publicKeys: String,
) {
    fun toModel() =
        NodeNum(nodeNum) to
            publicKeys
                .split(' ')
                .filter { it.isNotEmpty() }
                .map(::PublicKey)
                .toSet()
}

/** Who can connect to a collar by Bluetooth, as it said the last time. */
@Entity(
    tableName = "collar_bluetooth",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class CollarBluetoothEntity(
    @PrimaryKey val nodeNum: Long,
    val state: BluetoothState,
)

/** How the app left a collar. It stays when the app forgets the node, because it is for when the collar is reset. */
@Entity(tableName = "collar_copy")
internal data class CollarCopyEntity(
    @PrimaryKey val nodeNum: Long,
    val savedAt: Instant,
    /** As JSON, without secrets. */
    val configuration: String,
) {
    fun toModel() = CollarCopies.read(NodeNum(nodeNum), savedAt, configuration)
}

internal fun CollarCopy.toEntity() = CollarCopyEntity(node.value, savedAt, CollarCopies.textOf(this))

@Entity(
    tableName = "node_assignment",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("nodeNum", "unassignedAt"), Index("subjectId")],
)
internal data class NodeAssignmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: String,
    val nodeNum: Long,
    val assignedAt: Instant,
    val unassignedAt: Instant? = null,
    val publicKey: String? = null,
    val newKey: String? = null,
) {
    fun toModel() =
        NodeAssignment(
            SubjectId(subjectId),
            NodeNum(nodeNum),
            assignedAt,
            unassignedAt,
            publicKey = publicKey?.let(::PublicKey),
            newKey = newKey?.let(::PublicKey),
        )
}

@Entity(
    tableName = "telemetry",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("nodeNum", "rxTime")],
)
internal data class TelemetryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nodeNum: Long,
    val rxTime: Instant,
    val batteryPct: Int?,
    val voltage: Float?,
    val channelUtilizationPct: Float?,
    val airUtilTxPct: Float?,
) {
    fun toModel() = Telemetry(NodeNum(nodeNum), rxTime, batteryPct, voltage, channelUtilizationPct, airUtilTxPct)
}

internal fun Telemetry.toEntity() =
    TelemetryEntity(
        nodeNum = nodeNum.value,
        rxTime = rxTime,
        batteryPct = batteryPct,
        voltage = voltage,
        channelUtilizationPct = channelUtilizationPct,
        airUtilTxPct = airUtilTxPct,
    )
