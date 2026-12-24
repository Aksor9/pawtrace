package org.pawtrace.core.maps.http

import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import java.io.IOException
import java.net.HttpURLConnection
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Asks servers for maps, the only thing that the app takes from the network. It never says what it asks for in
 * its errors, because a URL can have the key of the user.
 *
 * @param client has to allow as many requests to one host as `maps.downloadConcurrency`. Its default is five.
 * @param userAgent identifies the app, as many servers require.
 * @param waits between attempts, for the short cuts of a weak network. After a long one, the whole download waits.
 */
class MapServer(
    private val client: OkHttpClient,
    private val userAgent: String,
    private val waits: List<Duration> = listOf(1.seconds, 4.seconds),
) {
    /** @param read gets a successful response, which is closed after it. */
    internal suspend fun <T> get(
        request: Request,
        read: (Response) -> AppResult<T>,
    ): AppResult<T> {
        val identified = request.newBuilder().header("User-Agent", userAgent).build()
        var attempt = client.newCall(identified).await(read)
        for (wait in waits) {
            if (!attempt.canRepeat) break
            delay(wait)
            attempt = client.newCall(identified).await(read)
        }
        return attempt.result
    }

    private class Attempt<T>(
        val result: AppResult<T>,
        /** It can work in a moment. */
        val canRepeat: Boolean = false,
    )

    private suspend fun <T> Call.await(read: (Response) -> AppResult<T>): Attempt<T> =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) = continuation.resume(interrupted())

                    // The network can also go away in the middle of the response.
                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) = continuation.resume(
                        try {
                            response.use { it.answer(read) }
                        } catch (_: IOException) {
                            interrupted()
                        },
                    )
                },
            )
        }

    private fun <T> Response.answer(read: (Response) -> AppResult<T>): Attempt<T> =
        when {
            isSuccessful -> {
                Attempt(read(this))
            }

            code >= HttpURLConnection.HTTP_INTERNAL_ERROR || code == HttpURLConnection.HTTP_CLIENT_TIMEOUT -> {
                interrupted()
            }

            // The server asks for a longer rest than the one here.
            code == TOO_MANY_REQUESTS -> {
                Attempt(AppResult.Err(AppError.MapDownloadInterrupted))
            }

            code == RANGE_NOT_SATISFIABLE -> {
                Attempt(AppResult.Err(AppError.MapFileDamaged))
            }

            code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN -> {
                Attempt(AppResult.Err(AppError.MapAccessDenied))
            }

            else -> {
                Attempt(AppResult.Err(AppError.MapNotAvailable))
            }
        }

    private fun <T> interrupted() = Attempt<T>(AppResult.Err(AppError.MapDownloadInterrupted), canRepeat = true)

    private companion object {
        const val TOO_MANY_REQUESTS = 429
        const val RANGE_NOT_SATISFIABLE = 416
    }
}
