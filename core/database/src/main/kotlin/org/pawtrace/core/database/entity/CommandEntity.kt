package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

@Entity(
    tableName = "command_log",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("nodeNum", "queuedAt"), Index("sentAt"), Index("finishedAt")],
)
internal data class CommandEntity(
    @PrimaryKey val id: String,
    val nodeNum: Long,
    val type: CommandType,
    val priority: CommandPriority,
    val status: CommandStatus,
    val queuedAt: Instant,
    val sentAt: Instant?,
    val finishedAt: Instant?,
    val errorCode: String?,
    val administratorKey: String?,
) {
    fun toModel() =
        CommandRecord(
            id = CommandRecordId(id),
            node = NodeNum(nodeNum),
            type = type,
            priority = priority,
            queuedAt = queuedAt,
            status = status,
            sentAt = sentAt,
            finishedAt = finishedAt,
            errorCode = errorCode,
            key = administratorKey?.let(::PublicKey),
        )
}

internal fun CommandRecord.toEntity() =
    CommandEntity(
        id = id.value,
        nodeNum = node.value,
        type = type,
        priority = priority,
        status = status,
        queuedAt = queuedAt,
        sentAt = sentAt,
        finishedAt = finishedAt,
        errorCode = errorCode,
        administratorKey = key?.base64,
    )
