package org.pawtrace.core.domain.map

import org.pawtrace.core.model.RegionId

/**
 * Runs [RegionDownload] for each region when there is network and space, also with the app closed. It tries
 * again, waiting more each time, while [RegionDownload.run] asks for it.
 */
public interface MapDownloadQueue {
    /** @param isUrgent if it was waiting to try again, it stops waiting. */
    public suspend fun add(
        id: RegionId,
        isUrgent: Boolean,
    )

    /** Stops it if it is running. */
    public suspend fun remove(id: RegionId)
}
