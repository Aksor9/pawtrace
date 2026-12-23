package org.pawtrace.core.domain.device

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.model.Heading

/** Compass of the phone. */
public interface HeadingSource {
    /**
     * Headings while someone collects: the sensor is off without collectors. A phone without a compass
     * emits nothing and completes.
     */
    public val headings: Flow<Heading>
}
