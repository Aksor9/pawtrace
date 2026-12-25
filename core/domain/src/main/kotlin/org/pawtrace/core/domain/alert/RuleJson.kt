package org.pawtrace.core.domain.alert

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.milliseconds

/** The rules as text, for the database and for the backups. */
public object RuleJson {
    public fun paramsOf(rule: AlertRule): String = Json.encodeToString(rule.toStored())

    public fun scopeOf(rule: AlertRule): String = Json.encodeToString(rule.common.scope.toStored())

    /** What [paramsOf] and [scopeOf] wrote, also in another version of the app. */
    public fun read(
        common: RuleCommon,
        scope: String,
        params: String,
    ): AlertRule =
        Json
            .decodeFromString<StoredRule>(params)
            .toModel(common.copy(scope = Json.decodeFromString<StoredScope>(scope).toModel()))
}

/**
 * JSON form of the parameters of a rule (SDD §10.2).
 *
 * The name of each class in the JSON ends with its version. To change the format of a type, add a class
 * with the next version and keep the old one, so that stored rules can still be read.
 */
@Serializable
internal sealed interface StoredRule {
    fun toModel(common: RuleCommon): AlertRule

    @Serializable
    @SerialName("leash/1")
    data class Leash(
        val maxDistanceM: Int?,
        /** `null` measures from the user. */
        val markerId: String?,
        /** The marker instead of the user, when nobody knows where the user is. */
        val fallbackId: String? = null,
    ) : StoredRule {
        override fun toModel(common: RuleCommon) =
            AlertRule.LeashDistance(
                common,
                maxDistanceM,
                markerId?.let { LeashReference.Marker(MarkerId(it)) } ?: LeashReference.User,
                fallbackId?.let(::MarkerId),
            )
    }

    @Serializable
    @SerialName("stale/1")
    data object Stale : StoredRule {
        override fun toModel(common: RuleCommon) = AlertRule.StalePosition(common)
    }

    @Serializable
    @SerialName("low-battery/1")
    data class LowBattery(
        val thresholdPct: Int?,
    ) : StoredRule {
        override fun toModel(common: RuleCommon) = AlertRule.LowBattery(common, thresholdPct)
    }

    @Serializable
    @SerialName("gateway-disconnected/1")
    data class GatewayDisconnected(
        val afterMs: Long?,
    ) : StoredRule {
        override fun toModel(common: RuleCommon) = AlertRule.GatewayDisconnected(common, afterMs?.milliseconds)
    }

    @Serializable
    @SerialName("geofence/1")
    data class Geofence(
        val geofenceId: String,
        val trigger: GeofenceTrigger,
    ) : StoredRule {
        override fun toModel(common: RuleCommon) = AlertRule.GeofenceCrossing(common, GeofenceId(geofenceId), trigger)
    }

    @Serializable
    @SerialName("speed/1")
    data class Speed(
        val thresholdKmh: Int,
        val sustainedForMs: Long,
    ) : StoredRule {
        override fun toModel(common: RuleCommon) = AlertRule.Speed(common, thresholdKmh, sustainedForMs.milliseconds)
    }

    @Serializable
    @SerialName("immobile/1")
    data class Immobile(
        val radiusM: Int?,
        val durationMs: Long?,
        val minDistanceFromUserM: Int?,
    ) : StoredRule {
        override fun toModel(common: RuleCommon) =
            AlertRule.Immobile(common, radiusM, durationMs?.milliseconds, minDistanceFromUserM)
    }
}

internal fun AlertRule.toStored(): StoredRule =
    when (this) {
        is AlertRule.LeashDistance -> {
            StoredRule.Leash(maxDistanceM, (reference as? LeashReference.Marker)?.id?.value, fallback?.value)
        }

        is AlertRule.StalePosition -> {
            StoredRule.Stale
        }

        is AlertRule.LowBattery -> {
            StoredRule.LowBattery(thresholdPct)
        }

        is AlertRule.GatewayDisconnected -> {
            StoredRule.GatewayDisconnected(after?.inWholeMilliseconds)
        }

        is AlertRule.GeofenceCrossing -> {
            StoredRule.Geofence(geofenceId.value, trigger)
        }

        is AlertRule.Speed -> {
            StoredRule.Speed(thresholdKmh, sustainedFor.inWholeMilliseconds)
        }

        is AlertRule.Immobile -> {
            StoredRule.Immobile(radiusM, duration?.inWholeMilliseconds, minDistanceFromUserM)
        }
    }

/** JSON form of the scope of a rule. Without groups or subjects, it is everyone. */
@Serializable
internal data class StoredScope(
    val groups: Set<String>? = null,
    val subjects: Set<String>? = null,
) {
    fun toModel(): AlertScope =
        when {
            groups != null -> AlertScope.Groups(groups.map(::GroupId).toSet())
            subjects != null -> AlertScope.Subjects(subjects.map(::SubjectId).toSet())
            else -> AlertScope.Everyone
        }
}

internal fun AlertScope.toStored(): StoredScope =
    when (this) {
        AlertScope.Everyone -> StoredScope()
        is AlertScope.Groups -> StoredScope(groups = ids.map { it.value }.toSet())
        is AlertScope.Subjects -> StoredScope(subjects = ids.map { it.value }.toSet())
    }
