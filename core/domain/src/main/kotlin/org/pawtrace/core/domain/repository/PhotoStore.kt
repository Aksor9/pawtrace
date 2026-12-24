package org.pawtrace.core.domain.repository

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/** Photos of the animals. The app has its own copies, so they do not depend on the gallery of the phone. */
public interface PhotoStore {
    /**
     * Copies the picture at [source], small and without its metadata, which can say where it was taken.
     * Returns the address of the copy, or fails with [AppError.PictureUnreadable].
     */
    public suspend fun add(source: String): AppResult<String>

    /** Deletes every copy that is not in [used]. */
    public suspend fun keepOnly(used: Set<String>): AppResult<Unit>
}
