package org.pawtrace.core.domain.device

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.pawtrace.core.model.Heading

/** What an arrow can trust of the phone (RF-GUI-01). */
public sealed interface Compass {
    /** It has not said anything yet. */
    public data object Starting : Compass

    public data class Steady(
        public val heading: Heading,
    ) : Compass

    /** It is not reliable until the user calibrates it, so an arrow stops where it was. */
    public data class Frozen(
        /** The last reliable one, or `null` if there has been none. */
        public val last: Heading? = null,
    ) : Compass

    /** The phone has none. */
    public data object Missing : Compass
}

/** The sensor is on only while someone collects. */
public val HeadingSource.compass: Flow<Compass>
    get() =
        flow {
            emit(Compass.Starting)
            var last: Heading? = null
            var isMissing = true
            headings.collect { heading ->
                isMissing = false
                if (!heading.needsCalibration) last = heading
                emit(if (heading.needsCalibration) Compass.Frozen(last) else Compass.Steady(heading))
            }
            if (isMissing) emit(Compass.Missing)
        }
