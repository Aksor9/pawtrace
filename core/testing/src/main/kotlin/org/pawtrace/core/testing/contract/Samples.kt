package org.pawtrace.core.testing.contract

import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Data for the contracts and for any other test. */
public object Samples {
    public val START: Instant = Instant.parse("2026-01-01T10:00:00Z")

    public val DOG: Species = Species(SpeciesId("dog"), "Dog", "dog")

    public val NODE: NodeNum = NodeNum(0xA1B2_C3D4)

    public val PLACE: LatLonE7 = LatLonE7.ofDegrees(42.6315, 0.6577)

    public fun subject(
        name: String,
        id: String = name,
    ): Subject = Subject(SubjectId(id), name, DOG.id, ColorArgb(0xFFE0_7A5F), "dog")

    /** A position [minute] minutes after [START]. */
    public fun fix(
        minute: Int,
        node: NodeNum = NODE,
        subject: SubjectId? = null,
        packetId: Long? = null,
        source: PositionSource = PositionSource.RADIO,
    ): PositionFix {
        val time = START + minute.minutes
        return PositionFix(node, PLACE, time, time, source, subjectId = subject, packetId = packetId)
    }
}
