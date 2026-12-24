package org.pawtrace.core.domain.map

import org.pawtrace.core.model.OfflineRegion

/** Tells the user how the downloads go while the app is not on screen. */
public interface MapDownloadNotices {
    public fun downloading(current: CurrentDownload)

    /** Nothing is downloading, at least for now. */
    public fun stopped()

    /** @param region if it is still pending, there is nothing to say yet. */
    public fun ended(region: OfflineRegion)
}
