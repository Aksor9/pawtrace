package org.pawtrace.core.maps.http

import okhttp3.HttpUrl
import okhttp3.Request
import okhttp3.Response
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.maps.pmtiles.ByteSource
import org.pawtrace.core.maps.pmtiles.Section
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicReference

/** A file on a server that lets it be read in parts. */
class HttpByteSource(
    private val url: HttpUrl,
    private val server: MapServer,
) : ByteSource {
    /** What identifies the content of the file. If it changes, the parts are of two different files. */
    private val version = AtomicReference<String?>()

    override suspend fun read(section: Section): AppResult<ByteArray> {
        val range = "${section.offset}-${section.end - 1}"
        val request =
            Request
                .Builder()
                .url(url)
                .header("Range", "bytes=$range")
                .build()
        return server.get(request) { response -> response.part(range, section.length) }
    }

    private fun Response.part(
        range: String,
        length: Long,
    ): AppResult<ByteArray> {
        val tag = header("ETag") ?: header("Last-Modified")
        return when {
            // It sends the whole file, which can be as big as the world.
            code != HttpURLConnection.HTTP_PARTIAL -> AppResult.Err(AppError.MapRangesNotAllowed)

            header("Content-Range")?.startsWith("bytes $range/") != true -> AppResult.Err(AppError.MapFileDamaged)

            !isOfFirstVersion(tag) -> AppResult.Err(AppError.MapDownloadInterrupted)

            else -> AppResult.Ok(body.source().readByteArray(length))
        }
    }

    private fun isOfFirstVersion(tag: String?): Boolean = version.compareAndSet(null, tag) || version.get() == tag
}
