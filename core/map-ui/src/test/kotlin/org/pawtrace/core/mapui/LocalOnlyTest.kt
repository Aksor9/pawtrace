package org.pawtrace.core.mapui

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.http.HttpRequest
import org.maplibre.android.http.HttpResponder
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class LocalOnlyTest {
    private val failures = mutableListOf<Int>()
    private val responder =
        object : HttpResponder {
            override fun onResponse(
                responseCode: Int,
                etag: String?,
                lastModified: String?,
                cacheControl: String?,
                expires: String?,
                retryAfter: String?,
                xRateLimitReset: String?,
                body: ByteArray?,
            ) = error("There can not be an answer")

            override fun handleFailure(
                type: Int,
                errorMessage: String?,
            ) {
                failures += type
            }
        }
    private val refused = mutableListOf<String>()
    private val request = RefusedRequest { refused += it }

    private fun execute() = request.executeRequest(responder, 0L, "https://example.org/0/0/0.pbf", "", "", "", false)

    @Test
    fun `every request fails for good, so that it is not repeated`() {
        execute()
        assertEquals(emptyList(), failures)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(HttpRequest.PERMANENT_ERROR), failures)
        assertEquals(listOf("https://example.org/0/0/0.pbf"), refused)
    }

    @Test
    fun `a cancelled request does not answer`() {
        execute()
        request.cancelRequest()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(emptyList(), failures)
    }
}
