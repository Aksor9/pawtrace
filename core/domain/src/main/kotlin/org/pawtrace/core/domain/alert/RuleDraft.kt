package org.pawtrace.core.domain.alert

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.settings.AppSettings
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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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
    /** Those that the user has written. The others follow their settings. */
    public val numbers: Map<RuleNumber, Int> = emptyMap(),
    /** Only for the leash: the marker from which it measures, or `null` for the user. */
    public val marker: String? = null,
    /** Only for the leash of the user: the marker that it uses when nobody knows where the user is. */
    public val fallback: String? = null,
    /** Only for a zone. */
    public val zone: String? = null,
    public val trigger: GeofenceTrigger = GeofenceTrigger.EXIT,
) {
    /** Those outside what their settings accept. */
    public val wrongNumbers: Set<RuleNumber>
        get() = type.numbers.filterNot { numbers[it]?.let(it.setting::accepts) ?: true }.toSet()

    /** What stops it from being saved, or nothing. */
    public val problems: Set<RuleProblem>
        get() =
            buildSet {
                if (type.hasScope && scope() == null) add(RuleProblem.NOBODY)
                if (type == RuleType.ZONE && zone == null) add(RuleProblem.NO_ZONE)
                if (wrongNumbers.isNotEmpty()) add(RuleProblem.WRONG_NUMBER)
            }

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
                AlertRule.LeashDistance(
                    common,
                    numbers[RuleNumber.LEASH_M],
                    reference,
                    fallback?.takeIf { marker == null }?.let(::MarkerId),
                )
            }

            RuleType.ZONE -> {
                AlertRule.GeofenceCrossing(common, GeofenceId(checkNotNull(zone)), trigger)
            }

            RuleType.STALE -> {
                AlertRule.StalePosition(common)
            }

            RuleType.BATTERY -> {
                AlertRule.LowBattery(common, numbers[RuleNumber.BATTERY_PCT])
            }

            RuleType.GATEWAY -> {
                AlertRule.GatewayDisconnected(common, numbers[RuleNumber.GATEWAY_SEC]?.seconds)
            }

            RuleType.SPEED -> {
                AlertRule.Speed(
                    common,
                    valueOf(RuleNumber.SPEED_KMH, settings),
                    valueOf(RuleNumber.SPEED_SEC, settings).seconds,
                )
            }

            RuleType.IMMOBILE -> {
                AlertRule.Immobile(
                    common,
                    numbers[RuleNumber.IMMOBILE_RADIUS_M],
                    numbers[RuleNumber.IMMOBILE_MIN]?.minutes,
                    numbers[RuleNumber.IMMOBILE_AWAY_M],
                )
            }
        }
    }

    /** The one of the rule or, without it, that of the settings. */
    public fun valueOf(
        number: RuleNumber,
        settings: AppSettings,
    ): Int = numbers[number] ?: settings[number.setting]

    public companion object {
        public fun of(rule: AlertRule): RuleDraft {
            val scope = rule.common.scope
            return RuleDraft(
                type = RuleType.of(rule),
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
                numbers = rule.numbers,
            ).withPlaces(rule)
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

        private val AlertRule.numbers: Map<RuleNumber, Int>
            get() =
                buildMap {
                    when (val rule = this@numbers) {
                        is AlertRule.LeashDistance -> {
                            rule.maxDistanceM?.let { put(RuleNumber.LEASH_M, it) }
                        }

                        is AlertRule.LowBattery -> {
                            rule.thresholdPct?.let { put(RuleNumber.BATTERY_PCT, it) }
                        }

                        is AlertRule.GatewayDisconnected -> {
                            rule.after?.let { put(RuleNumber.GATEWAY_SEC, it.inWholeSeconds.toInt()) }
                        }

                        is AlertRule.Speed -> {
                            put(RuleNumber.SPEED_KMH, rule.thresholdKmh)
                            put(RuleNumber.SPEED_SEC, rule.sustainedFor.inWholeSeconds.toInt())
                        }

                        is AlertRule.Immobile -> {
                            rule.duration?.let { put(RuleNumber.IMMOBILE_MIN, it.inWholeMinutes.toInt()) }
                            rule.radiusM?.let { put(RuleNumber.IMMOBILE_RADIUS_M, it) }
                            rule.minDistanceFromUserM?.let { put(RuleNumber.IMMOBILE_AWAY_M, it) }
                        }

                        is AlertRule.GeofenceCrossing, is AlertRule.StalePosition -> {}
                    }
                }
    }
}

public enum class RuleProblem {
    /** It is for some groups or animals, and there is none. */
    NOBODY,

    /** It is about a zone, and it does not say which one. */
    NO_ZONE,

    /** One is outside what its setting accepts. */
    WRONG_NUMBER,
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
