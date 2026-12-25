package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Severity

/**
 * A number that a rule can have of its own.
 *
 * @property setting what it is worth if the rule does not have it, and what it accepts.
 */
public enum class RuleNumber(
    public val setting: IntSetting,
) {
    LEASH_M(Defaults.ALERT_LEASH_DISTANCE_M),
    BATTERY_PCT(Defaults.ALERT_LOW_BATTERY_PCT),
    GATEWAY_SEC(Defaults.ALERT_GATEWAY_DISCONNECTED_SEC),
    SPEED_KMH(Defaults.ALERT_SPEED_THRESHOLD_KMH),
    SPEED_SEC(Defaults.ALERT_SPEED_SUSTAINED_SEC),
    IMMOBILE_MIN(Defaults.ALERT_IMMOBILE_DURATION_MIN),
    IMMOBILE_RADIUS_M(Defaults.ALERT_IMMOBILE_RADIUS_M),
    IMMOBILE_AWAY_M(Defaults.ALERT_IMMOBILE_MIN_DISTANCE_FROM_USER_M),
}

/**
 * What a rule can watch.
 *
 * @property severity the one of a new rule (SDD §13.1).
 * @property numbers those that it can have. The first one is what best tells the rule from others of its type.
 */
public enum class RuleType(
    public val severity: Severity,
    public vararg val numbers: RuleNumber,
) {
    LEASH(Severity.WARNING, RuleNumber.LEASH_M),
    ZONE(Severity.WARNING),

    /** Its limits are those of the freshness of each animal. */
    STALE(Severity.WARNING),
    IMMOBILE(Severity.WARNING, RuleNumber.IMMOBILE_MIN, RuleNumber.IMMOBILE_RADIUS_M, RuleNumber.IMMOBILE_AWAY_M),
    BATTERY(Severity.INFO, RuleNumber.BATTERY_PCT),
    GATEWAY(Severity.WARNING, RuleNumber.GATEWAY_SEC),
    SPEED(Severity.INFO, RuleNumber.SPEED_KMH, RuleNumber.SPEED_SEC),
    ;

    /** The one about the gateway is not about any animal. */
    public val hasScope: Boolean get() = this != GATEWAY

    public companion object {
        public fun of(rule: AlertRule): RuleType =
            when (rule) {
                is AlertRule.LeashDistance -> LEASH
                is AlertRule.StalePosition -> STALE
                is AlertRule.LowBattery -> BATTERY
                is AlertRule.GatewayDisconnected -> GATEWAY
                is AlertRule.Speed -> SPEED
                is AlertRule.GeofenceCrossing -> ZONE
                is AlertRule.Immobile -> IMMOBILE
            }
    }
}
