package org.pawtrace.core.domain.alert

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.seconds

/**
 * What a rule can watch, as far as the user can choose it now. The immobility arrives with its evaluation (S8-T07).
 *
 * @property limit the number that decides, and what it is worth if the rule has none.
 * @property severity the one of a new rule (SDD §13.1).
 */
public enum class RuleType(
    public val limit: IntSetting?,
    public val severity: Severity,
) {
    LEASH(Defaults.ALERT_LEASH_DISTANCE_M, Severity.WARNING),
    ZONE(limit = null, Severity.WARNING),

    /** Its limits are those of the freshness of each animal. */
    STALE(limit = null, Severity.WARNING),
    BATTERY(Defaults.ALERT_LOW_BATTERY_PCT, Severity.INFO),
    GATEWAY(Defaults.ALERT_GATEWAY_DISCONNECTED_SEC, Severity.WARNING),
    SPEED(Defaults.ALERT_SPEED_THRESHOLD_KMH, Severity.INFO),
    ;

    /** The one about the gateway is not about any animal. */
    public val hasScope: Boolean get() = this != GATEWAY

    public companion object {
        /** `null` if there is no form for it yet. */
        public fun of(rule: AlertRule): RuleType? =
            when (rule) {
                is AlertRule.LeashDistance -> LEASH
                is AlertRule.StalePosition -> STALE
                is AlertRule.LowBattery -> BATTERY
                is AlertRule.GatewayDisconnected -> GATEWAY
                is AlertRule.Speed -> SPEED
                is AlertRule.GeofenceCrossing -> ZONE
                is AlertRule.Immobile -> null
            }
    }
}

public enum class RuleAudience { EVERYONE, GROUPS, SUBJECTS }

/** What the user has written about a rule, complete or not. It can be kept while the app is not in use. */
@Serializable
public data class RuleDraft(
    public val type: RuleType,
    public val severity: Severity = type.severity,
    public val enabled: Boolean = true,
    public val outingOnly: Boolean = true,
    public val audience: RuleAudience = RuleAudience.EVERYONE,
    /** The chosen ones are kept when the user changes the audience, in case it was a mistake. */
    public val groups: Set<String> = emptySet(),
    public val subjects: Set<String> = emptySet(),
    /** `null` follows the setting of [type]. */
    public val limit: Int? = null,
    /** Only for the speed. `null` follows its setting. */
    public val sustainedSec: Int? = null,
    /** Only for the leash: the marker from which it measures, or `null` for the user. */
    public val marker: String? = null,
    /** Only for the leash of the user: the marker that it uses when nobody knows where the user is. */
    public val fallback: String? = null,
    /** Only for a zone. */
    public val zone: String? = null,
    public val trigger: GeofenceTrigger = GeofenceTrigger.EXIT,
) {
    /** What stops it from being saved, or nothing. */
    public val problems: Set<RuleProblem>
        get() =
            buildSet {
                if (type.hasScope && scope() == null) add(RuleProblem.NOBODY)
                if (type == RuleType.ZONE && zone == null) add(RuleProblem.NO_ZONE)
                if (!isValid(limit, type.limit)) add(RuleProblem.WRONG_LIMIT)
                if (!isValid(sustainedSec, Defaults.ALERT_SPEED_SUSTAINED_SEC)) add(RuleProblem.WRONG_DURATION)
            }

    private fun isValid(
        value: Int?,
        setting: IntSetting?,
    ) = value == null || setting == null || setting.accepts(value)

    private fun scope(): AlertScope? =
        when (audience) {
            RuleAudience.EVERYONE -> {
                AlertScope.Everyone
            }

            RuleAudience.GROUPS -> {
                groups.takeIf { it.isNotEmpty() }?.let { ids -> AlertScope.Groups(ids.map(::GroupId).toSet()) }
            }

            RuleAudience.SUBJECTS -> {
                subjects.takeIf { it.isNotEmpty() }?.let { ids -> AlertScope.Subjects(ids.map(::SubjectId).toSet()) }
            }
        }

    /**
     * What the form does not show stays as it is in [old]. It is `null` while there are [problems].
     *
     * @param settings what a speed without numbers is worth, because its rule always has them.
     */
    public fun toRule(
        id: RuleId,
        settings: AppSettings,
        old: AlertRule? = null,
    ): AlertRule? {
        val scope = if (type.hasScope) scope() else AlertScope.Everyone
        if (scope == null || problems.isNotEmpty()) return null
        val common = RuleCommon(id, severity, scope, enabled, outingOnly, old?.common?.cooldown)
        return when (type) {
            RuleType.LEASH -> {
                val reference = marker?.let { LeashReference.Marker(MarkerId(it)) } ?: LeashReference.User
                AlertRule.LeashDistance(common, limit, reference, fallback?.takeIf { marker == null }?.let(::MarkerId))
            }

            RuleType.ZONE -> {
                AlertRule.GeofenceCrossing(common, GeofenceId(checkNotNull(zone)), trigger)
            }

            RuleType.STALE -> {
                AlertRule.StalePosition(common)
            }

            RuleType.BATTERY -> {
                AlertRule.LowBattery(common, limit)
            }

            RuleType.GATEWAY -> {
                AlertRule.GatewayDisconnected(common, limit?.seconds)
            }

            RuleType.SPEED -> {
                AlertRule.Speed(
                    common,
                    limit ?: settings[Defaults.ALERT_SPEED_THRESHOLD_KMH],
                    (sustainedSec ?: settings[Defaults.ALERT_SPEED_SUSTAINED_SEC]).seconds,
                )
            }
        }
    }

    public companion object {
        /** `null` if there is no form for this type of rule yet. */
        public fun of(rule: AlertRule): RuleDraft? {
            val scope = rule.common.scope
            return RuleType.of(rule)?.let { type ->
                RuleDraft(
                    type = type,
                    severity = rule.common.severity,
                    enabled = rule.common.enabled,
                    outingOnly = rule.common.outingOnly,
                    audience = scope.audience,
                    groups =
                        (scope as? AlertScope.Groups)
                            ?.ids
                            .orEmpty()
                            .map { it.value }
                            .toSet(),
                    subjects =
                        (scope as? AlertScope.Subjects)
                            ?.ids
                            .orEmpty()
                            .map { it.value }
                            .toSet(),
                    limit = rule.limit,
                    sustainedSec = (rule as? AlertRule.Speed)?.sustainedFor?.inWholeSeconds?.toInt(),
                ).withPlaces(rule)
            }
        }

        private fun RuleDraft.withPlaces(rule: AlertRule): RuleDraft =
            when (rule) {
                is AlertRule.LeashDistance -> {
                    val marker = (rule.reference as? LeashReference.Marker)?.id
                    copy(marker = marker?.value, fallback = rule.fallback?.value)
                }

                is AlertRule.GeofenceCrossing -> {
                    copy(zone = rule.geofenceId.value, trigger = rule.trigger)
                }

                else -> {
                    this
                }
            }

        private val AlertScope.audience: RuleAudience
            get() =
                when (this) {
                    AlertScope.Everyone -> RuleAudience.EVERYONE
                    is AlertScope.Groups -> RuleAudience.GROUPS
                    is AlertScope.Subjects -> RuleAudience.SUBJECTS
                }

        private val AlertRule.limit: Int?
            get() =
                when (this) {
                    is AlertRule.LeashDistance -> maxDistanceM
                    is AlertRule.LowBattery -> thresholdPct
                    is AlertRule.GatewayDisconnected -> after?.inWholeSeconds?.toInt()
                    is AlertRule.Speed -> thresholdKmh
                    else -> null
                }
    }
}

public enum class RuleProblem {
    /** It is for some groups or animals, and there is none. */
    NOBODY,

    /** It is about a zone, and it does not say which one. */
    NO_ZONE,

    /** Outside what its setting accepts. */
    WRONG_LIMIT,
    WRONG_DURATION,
}

/** The same rule, watching or not. */
public fun AlertRule.withEnabled(isEnabled: Boolean): AlertRule {
    val common = common.copy(enabled = isEnabled)
    return when (this) {
        is AlertRule.LeashDistance -> copy(common = common)
        is AlertRule.StalePosition -> copy(common = common)
        is AlertRule.LowBattery -> copy(common = common)
        is AlertRule.GatewayDisconnected -> copy(common = common)
        is AlertRule.GeofenceCrossing -> copy(common = common)
        is AlertRule.Speed -> copy(common = common)
        is AlertRule.Immobile -> copy(common = common)
    }
}
