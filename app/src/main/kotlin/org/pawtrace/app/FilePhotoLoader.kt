package org.pawtrace.app

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.designsystem.component.PhotoLoader
import javax.inject.Inject
import javax.inject.Singleton

/** Opens the photos that the app keeps, not larger than the screen needs, and remembers the last ones. */
@Singleton
class FilePhotoLoader
    @Inject
    constructor(
        private val dispatchers: DispatcherProvider,
    ) : PhotoLoader {
        private data class Key(
            val uri: String,
            val side: Int,
        )

        private val cache =
            object : LruCache<Key, ImageBitmap>(CACHE_BYTES) {
                override fun sizeOf(
                    key: Key,
                    value: ImageBitmap,
                ): Int = value.asAndroidBitmap().allocationByteCount
            }

        /** A file never changes: another photo has another name. */
        override suspend fun load(
            uri: String,
            side: Int,
        ): ImageBitmap? {
            val key = Key(uri, side)
            return cache[key]
                ?: withContext(dispatchers.io) { Uri.parse(uri).path?.let { read(it, side) } }
                    ?.also { cache.put(key, it) }
        }

        private fun read(
            path: String,
            side: Int,
        ): ImageBitmap? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            val shortest = minOf(options.outWidth, options.outHeight)
            options.inSampleSize = (shortest / side).coerceAtLeast(1).takeHighestOneBit()
            options.inJustDecodeBounds = false
            return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
        }

        private companion object {
            /** About a hundred animals in a list. */
            const val CACHE_BYTES = 16 * 1024 * 1024
        }
    }
