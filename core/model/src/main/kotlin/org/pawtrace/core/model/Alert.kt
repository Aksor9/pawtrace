package org.pawtrace.core.model

import kotlin.time.Duration
import kotlin.time.Instant

/** How loudly an alert is presented (SDD §13.4). Ordered from least to most severe. */
public enum class Severity {
    INFO,
    WARNING,
    CRITICAL,
}

/** Which subjects a rule applies to. */
public sealed interface AlertScope {
    public data object Everyone : AlertScope

    public data class Groups(
        public val ids: Set<GroupId>,
    ) : AlertScope {
        init {
            require(ids.isNotEmpty()) { "Empty scope" }
        }
    }

    public data class Subjects(
        public val ids: Set<SubjectId>,
    ) : AlertScope {
        init {
            require(ids.isNotEmpty()) { "Empty scope" }
        }
    }
}

/** What every rule has in common, whatever its type. */
public data class RuleCommon(
    public val id: RuleId,
    public val severity: Severity,
    public val scope: AlertScope = AlertScope.Everyone,
    public val enabled: Boolean = true,
    public val outingOnly: Boolean = false,
    /** `null` uses the global setting. */
    public val cooldown: Duration? = null,
)

/**
 * A declarative alert rule (SDD §13.1). A `null` threshold inherits the value of the subject or the
 * global setting, so that rules never carry their own defaults.
 */
public sealed interface AlertRule {
    public val common: RuleCommon

    /** Virtual leash: the subject is too far from [reference]. */
    public data class LeashDistance(
        override val common: RuleCommon,
        public val maxDistanceM: Int? = null,
        public val reference: LeashReference = LeashReference.User,
        /** From where it measures when nobody knows where the user is. Without it, the rule waits. */
        public val fallback: MarkerId? = null,
    ) : AlertRule {
        init {
            requirePositive(maxDistanceM)
        }
    }

    /** No position for longer than the freshness thresholds. */
    public data class StalePosition(
        override val common: RuleCommon,
    ) : AlertRule

    public data class LowBattery(
        override val common: RuleCommon,
        public val thresholdPct: Int? = null,
    ) : AlertRule {
        init {
            require(thresholdPct == null || thresholdPct in PERCENT) { "Battery out of range" }
        }
    }

    public data class GatewayDisconnected(
        override val common: RuleCommon,
        public val after: Duration? = null,
    ) : AlertRule {
        init {
            requirePositive(after)
        }
    }

    public data class GeofenceCrossing(
        override val common: RuleCommon,
        public val geofenceId: GeofenceId,
        public val trigger: GeofenceTrigger,
    ) : AlertRule

    /** Sustained abnormal speed, such as a chase. */
    public data class Speed(
        override val common: RuleCommon,
        public val thresholdKmh: Int,
        public val sustainedFor: Duration,
    ) : AlertRule {
        init {
            requirePositive(thresholdKmh)
            requirePositive(sustainedFor)
        }
    }

    /** The subject stays still, far from the user (NF-02). */
    public data class Immobile(
        override val common: RuleCommon,
        public val radiusM: Int? = null,
        public val duration: Duration? = null,
        public val minDistanceFromUserM: Int? = null,
    ) : AlertRule {
        init {
            requirePositive(radiusM)
            requirePositive(duration)
            require(minDistanceFromUserM == null || minDistanceFromUserM >= 0) { "Negative distance" }
        }
    }
}

/** The point from which the virtual leash is measured. */
public sealed interface LeashReference {
    public data object User : LeashReference

    public data class Marker(
        public val id: MarkerId,
    ) : LeashReference
}

public enum class GeofenceTrigger {
    EXIT,
    ENTER,
}

/** One time that a rule fired. [subjectId] is `null` for rules about the gateway. */
public data class AlertEvent(
    public val id: AlertEventId,
    public val ruleId: RuleId,
    public val severity: Severity,
    public val triggeredAt: Instant,
    public val subjectId: SubjectId? = null,
    public val outingId: OutingId? = null,
    public val acknowledgedAt: Instant? = null,
    /** The user wants to be told again at this time, if nothing has changed. */
    public val snoozedUntil: Instant? = null,
    public val resolvedAt: Instant? = null,
    /** `null` in the alerts that did not store it. */
    public val details: AlertDetails? = null,
) {
    init {
        require(acknowledgedAt == null || acknowledgedAt >= triggeredAt) { "Acknowledged before it fired" }
        require(resolvedAt == null || resolvedAt >= triggeredAt) { "Resolved before it fired" }
    }

    public val isActive: Boolean
        get() = resolvedAt == null
}

/** From where the distance of an alert was measured. */
public enum class DistanceOrigin {
    PHONE,

    /** Its GPS, because it goes with the user. */
    GATEWAY,
    MARKER,
}

/** What was measured when the alert fired, to say it with words. */
public sealed interface AlertDetails {
    public data class Distance(
        public val distanceM: Int,
        public val limitM: Int,
        public val origin: DistanceOrigin = DistanceOrigin.PHONE,
        /** The position had no trustworthy time. */
        public val isTimeApproximate: Boolean = false,
    ) : AlertDetails {
        init {
            require(distanceM >= 0) { "Negative distance" }
            requirePositive(limitM)
        }
    }

    /** The time of the last position of the animal, or when the connection with the gateway was lost. */
    public data class Silence(
        public val since: Instant,
    ) : AlertDetails

    public data class BatteryLevel(
        public val percent: Int,
    ) : AlertDetails {
        init {
            require(percent in PERCENT) { "Battery out of range" }
        }
    }

    public data class Crossing(
        public val geofenceName: String,
        public val trigger: GeofenceTrigger,
        public val isTimeApproximate: Boolean = false,
    ) : AlertDetails

    public data class Pace(
        public val kmh: Int,
    ) : AlertDetails {
        init {
            requirePositive(kmh)
        }
    }

    /** The animal has not moved since [since]. */
    public data class Stillness(
        public val since: Instant,
        /** From the user, or `null` if nobody knows where the user is. */
        public val distanceM: Int? = null,
        public val isTimeApproximate: Boolean = false,
    ) : AlertDetails {
        init {
            require(distanceM == null || distanceM >= 0) { "Negative distance" }
        }
    }
}

private fun requirePositive(value: Int?) = require(value == null || value > 0) { "Expected a positive value" }

private fun requirePositive(value: Duration?) =
    require(value == null || value.isPositive()) {
        "Expected a positive duration"
    }
