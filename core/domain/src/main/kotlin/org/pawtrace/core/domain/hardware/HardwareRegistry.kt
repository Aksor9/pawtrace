package org.pawtrace.core.domain.hardware

import org.pawtrace.core.common.AppResult

/** What each model of tracker can do (NF-11). */
public interface HardwareRegistry {
    /**
     * Capabilities of a Meshtastic hardware model, for example `TRACKER_T1000_E`. A model that is
     * unknown, or `null`, gets [HardwareCapabilities.CONSERVATIVE].
     */
    public suspend fun capabilitiesOf(hwModel: String?): AppResult<HardwareCapabilities>
}
