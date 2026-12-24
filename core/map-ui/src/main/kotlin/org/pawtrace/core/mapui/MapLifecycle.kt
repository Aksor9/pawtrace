package org.pawtrace.core.mapui

import android.content.ComponentCallbacks
import android.content.res.Configuration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

/** The calls that a `MapView` needs from its owner. */
internal interface MapLifecycleCallbacks {
    fun onStart()

    fun onResume()

    fun onPause()

    fun onStop()

    fun onDestroy()

    fun onLowMemory()
}

/**
 * Tells the map in which state is the screen. In Compose the map can leave a screen that is still
 * there, and the screen can be destroyed with the map in it: the calls are always paired in both cases.
 */
internal class MapLifecycle(
    private val map: MapLifecycleCallbacks,
) : LifecycleEventObserver,
    ComponentCallbacks {
    private var state = Lifecycle.State.CREATED

    override fun onStateChanged(
        source: LifecycleOwner,
        event: Lifecycle.Event,
    ) = moveTo(event.targetState)

    /** The map leaves the screen for good. */
    fun release() = moveTo(Lifecycle.State.DESTROYED)

    private fun moveTo(target: Lifecycle.State) {
        while (state != Lifecycle.State.DESTROYED && state != target) {
            state = if (state < target) up() ?: return else down()
        }
    }

    private fun up(): Lifecycle.State? =
        when (state) {
            Lifecycle.State.CREATED -> {
                map.onStart()
                Lifecycle.State.STARTED
            }

            Lifecycle.State.STARTED -> {
                map.onResume()
                Lifecycle.State.RESUMED
            }

            else -> {
                null
            }
        }

    private fun down(): Lifecycle.State =
        when (state) {
            Lifecycle.State.RESUMED -> {
                map.onPause()
                Lifecycle.State.STARTED
            }

            Lifecycle.State.STARTED -> {
                map.onStop()
                Lifecycle.State.CREATED
            }

            else -> {
                map.onDestroy()
                Lifecycle.State.DESTROYED
            }
        }

    override fun onConfigurationChanged(newConfig: Configuration) {
        // Compose creates the map again if it has to.
    }

    @Deprecated("Android calls it only up to Android 14")
    override fun onLowMemory() = map.onLowMemory()
}
