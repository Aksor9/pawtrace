package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.PhotoStore

/** @param pictures the addresses that can be opened as a picture. */
public class InMemoryPhotoStore(
    private vararg val pictures: String,
) : PhotoStore {
    /** The copies that exist. */
    public val photos: MutableSet<String> = mutableSetOf()
    private var added = 0

    override suspend fun add(source: String): AppResult<String> {
        if (source !in pictures) return AppResult.Err(AppError.PictureUnreadable)
        added++
        val copy = "file:///photos/$added.jpg"
        photos += copy
        return AppResult.Ok(copy)
    }

    override suspend fun keepOnly(used: Set<String>): AppResult<Unit> {
        photos.retainAll(used)
        return DONE
    }
}
