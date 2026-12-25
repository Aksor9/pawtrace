package org.pawtrace.core.domain.alert

import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Each rule has its own state for each animal. Those about the gateway have no animal. */
public data class AlertKey(
    public val rule: RuleId,
    public val subject: SubjectId? = null,
)

public val AlertEvent.key: AlertKey
    get() = AlertKey(ruleId, subjectId)

/** The last alert of a rule and an animal. */
public data class AlertRecord(
    public val event: AlertEvent,
    /** The last time that the user was told, or `null` if this process has not done it. */
    public val shownAt: Instant? = null,
)

/** Where a rule is with an animal (SDD §13.2). */
public enum class AlertPhase {
    /** There is not enough data to evaluate it, such as a virtual leash when nobody knows where the user is. */
    PAUSED,
    INACTIVE,

    /** The condition is true, but it still has to be confirmed. */
    PENDING,
    ACTIVE,
    ACKNOWLEDGED,

    /** The condition is true again too soon after the last alert. */
    COOLDOWN,
}

/** What has to be stored and told to the user. */
public sealed interface AlertChange {
    public data class Raised(
        public val key: AlertKey,
        public val severity: Severity,
        public val details: AlertDetails,
    ) : AlertChange

    /** The same alert is now more severe, so it has to be acknowledged again. */
    public data class Escalated(
        public val event: AlertEvent,
        public val severity: Severity,
        public val details: AlertDetails,
    ) : AlertChange

    /** It is critical and nobody has answered, or the user asked to be told again now. */
    public data class Repeated(
        public val event: AlertEvent,
    ) : AlertChange

    public data class Resolved(
        public val event: AlertEvent,
    ) : AlertChange
}

public data class AlertEvaluation(
    public val phases: Map<AlertKey, AlertPhase>,
    public val changes: List<AlertChange>,
)
