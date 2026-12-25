package org.pawtrace.core.domain.nodes

import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.time.Instant

/** A collar that somebody has set up with the app, as they left it (RF-EXP-05). */
public data class OwnedCollar(
    public val node: NodeNum,
    /** The gateway of whoever set it up. Theirs is the word on who else can change it. */
    public val owner: NodeContact,
    /** How it works while nobody needs it faster. */
    public val intervals: TrackerIntervals,
    /** Of what two phones say about the same collar, the last one is good. */
    public val setUpAt: Instant,
) {
    /** Whether this says something new to a phone that knows [known]. */
    public fun isNewerThan(known: OwnedCollar?): Boolean = known == null || setUpAt > known.setUpAt
}
