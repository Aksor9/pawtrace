package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.json.Json
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@Entity(tableName = "alert_rule")
internal data class AlertRuleEntity(
    @PrimaryKey val id: String,
    val severity: Severity,
    val scopeJson: String,
    val paramsJson: String,
    val cooldownMs: Long?,
    val enabled: Boolean,
    val outingOnly: Boolean,
) {
    fun toModel(): AlertRule {
        val common =
            RuleCommon(
                id = RuleId(id),
                severity = severity,
                scope = Json.decodeFromString<StoredScope>(scopeJson).toModel(),
                enabled = enabled,
                outingOnly = outingOnly,
                cooldown = cooldownMs?.milliseconds,
            )
        return Json.decodeFromString<StoredRule>(paramsJson).toModel(common)
    }
}

internal fun AlertRule.toEntity() =
    AlertRuleEntity(
        id = common.id.value,
        severity = common.severity,
        scopeJson = Json.encodeToString(common.scope.toStored()),
        paramsJson = Json.encodeToString(toStored()),
        cooldownMs = common.cooldown?.inWholeMilliseconds,
        enabled = common.enabled,
        outingOnly = common.outingOnly,
    )

/** [ruleId] is not a foreign key: the history stays when the rule is deleted. */
@Entity(
    tableName = "alert_event",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = OutingEntity::class,
            parentColumns = ["id"],
            childColumns = ["outingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("outingId", "triggeredAt"), Index("subjectId"), Index("resolvedAt")],
)
internal data class AlertEventEntity(
    @PrimaryKey val id: String,
    val ruleId: String,
    val severity: Severity,
    val triggeredAt: Instant,
    val subjectId: String?,
    val outingId: String?,
    val acknowledgedAt: Instant?,
    val snoozedUntil: Instant?,
    val resolvedAt: Instant?,
    val payloadJson: String?,
) {
    fun toModel() =
        AlertEvent(
            id = AlertEventId(id),
            ruleId = RuleId(ruleId),
            severity = severity,
            triggeredAt = triggeredAt,
            subjectId = subjectId?.let(::SubjectId),
            outingId = outingId?.let(::OutingId),
            acknowledgedAt = acknowledgedAt,
            snoozedUntil = snoozedUntil,
            resolvedAt = resolvedAt,
            details = payloadJson?.let { Json.decodeFromString<StoredDetails>(it).toModel() },
        )
}

internal fun AlertEvent.toEntity() =
    AlertEventEntity(
        id = id.value,
        ruleId = ruleId.value,
        severity = severity,
        triggeredAt = triggeredAt,
        subjectId = subjectId?.value,
        outingId = outingId?.value,
        acknowledgedAt = acknowledgedAt,
        snoozedUntil = snoozedUntil,
        resolvedAt = resolvedAt,
        payloadJson = details?.let { Json.encodeToString(it.toStored()) },
    )
