package org.pawtrace.feature.subjects

import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.tracking.Battery
import org.pawtrace.core.domain.tracking.LastPosition
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.testing.contract.Samples
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Data for the tests of this module. */
internal object Animals {
    val dog = Species(SpeciesId("dog"), "Dog", "dog-side")
    val horse = Species(SpeciesId("horse"), "Horse", "horse", maxSpeedKmh = 70)
    val nala = Samples.subject("Nala").copy(color = ColorArgb(0xFFC8_553D), iconKey = "initial")
    val bimba = Samples.subject("Bimba").copy(color = ColorArgb(0xFF4A_7BB5), iconKey = "dog")
    val kira = Samples.subject("Kira").copy(color = ColorArgb(0xFF2E_8B62), iconKey = "paw")

    val statuses =
        listOf(
            SubjectStatus(bimba, Freshness.LIVE, position(20.seconds.inWholeSeconds), Battery(80, isLow = false)),
            SubjectStatus(kira, Freshness.NO_DATA),
            SubjectStatus(nala, Freshness.STALE, position(12.minutes.inWholeSeconds), Battery(15, isLow = true)),
        )

    private fun position(ageSec: Long) =
        LastPosition(Samples.fix(minute = 0), ageSec.seconds, PositionUncertainty.Unknown(0.0))
}
