package org.pawtrace.core.domain.outing

import org.pawtrace.core.domain.activity.ActivityStats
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
    /** `null` while the app computes it. */
    public val user: ActivityStats? = null,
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
    /** `null` while the app computes it, and if the user left the animal out. */
    public val stats: ActivityStats? = null,
    public val isLeftOut: Boolean = false,
)
