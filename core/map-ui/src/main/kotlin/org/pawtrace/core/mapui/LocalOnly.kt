package org.pawtrace.core.mapui

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.maplibre.android.LibraryLoaderProvider
import org.maplibre.android.MapLibre
import org.maplibre.android.ModuleProvider
import org.maplibre.android.http.HttpRequest
import org.maplibre.android.http.HttpResponder
import org.maplibre.android.module.loader.LibraryLoaderProviderImpl
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Keeps MapLibre off the network. Styles, glyphs and regions are local files, so a request can only be
 * a mistake, and it would tell a third party where the user is.
 */
internal object LocalOnly : ModuleProvider {
    /** What MapLibre tried to download. The tests check that it is always empty. */
    val refused: MutableList<String> = CopyOnWriteArrayList()

    /** Prepares MapLibre. It must run before the first map is created, and repeating it is harmless. */
    fun install(context: Context) {
        MapLibre.setModuleProvider(this)
        MapLibre.getInstance(context)
    }

    override fun createHttpRequest(): HttpRequest = RefusedRequest { refused += it }

    override fun createLibraryLoaderProvider(): LibraryLoaderProvider = LibraryLoaderProviderImpl()
}

/** Fails without opening a connection. */
internal class RefusedRequest(
    private val onRefused: (url: String) -> Unit,
) : HttpRequest {
    private val handler = Handler(Looper.getMainLooper())

    override fun executeRequest(
        responder: HttpResponder,
        nativePtr: Long,
        resourceUrl: String,
        dataRange: String,
        etag: String,
        modified: String,
        offlineUsage: Boolean,
    ) {
        onRefused(resourceUrl)
        // MapLibre is not ready for the answer until this function returns.
        handler.post { responder.handleFailure(HttpRequest.PERMANENT_ERROR, "PawTrace maps are offline") }
    }

    override fun cancelRequest() = handler.removeCallbacksAndMessages(null)
}
