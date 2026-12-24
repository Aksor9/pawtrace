package org.pawtrace.core.domain.outing

import org.pawtrace.core.domain.activity.Route
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.Subject
import kotlin.time.Duration

/** What happened in an outing, or what has happened until now (RF-SAL-03). */
public data class OutingSummary(
    public val outing: Outing,
    public val duration: Duration,
    /** Sorted by name. */
    public val animals: List<AnimalSummary>,
    /** Oldest first. */
    public val alerts: List<OutingAlert> = emptyList(),
    /** How long the app was not running, and could store nothing. */
    public val interruption: Duration = Duration.ZERO,
)

public data class OutingAlert(
    public val event: AlertEvent,
    /** `null` for those about the gateway. */
    public val subjectName: String? = null,
)

public data class AnimalSummary(
    public val subject: Subject,
    public val route: Route,
    /** From the user. `null` if nobody could measure it. */
    public val farthestM: Double? = null,
    /** How much of the outing the [route] covers. */
    public val coveragePct: Int = 0,
)
