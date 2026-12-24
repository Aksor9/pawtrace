package org.pawtrace.core.mapui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.roundToInt

/**
 * The average of each second in which the map draws. The map does not draw when nothing moves, and those
 * pauses do not count.
 */
internal class FrameRate {
    private var frames = 0
    private var seconds = 0.0

    /** Of one frame, from the time since the previous one. Returns the average when there is one. */
    fun add(framesPerSecond: Double): Int? {
        if (framesPerSecond >= PAUSE) {
            frames++
            seconds += 1 / framesPerSecond
        }
        if (seconds < 1) return null
        return (frames / seconds).roundToInt().also {
            frames = 0
            seconds = 0.0
        }
    }

    private companion object {
        const val PAUSE = 4
    }
}

/**
 * Writes the frame rate in the log when somebody asks for it from a computer, before opening the app
 * (`docs/testing/hardware-checklist.md`):
 *
 * ```
 * adb shell setprop log.tag.PawTraceFps DEBUG
 * ```
 *
 * The map has a surface of its own, and the usual tools of Android do not count its frames.
 */
@Composable
internal fun FrameRateEffect(map: MapLibreMap) =
    DisposableEffect(map) {
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            val rate = FrameRate()
            map.setOnFpsChangedListener { frame -> rate.add(frame)?.let { Log.d(TAG, "$it") } }
        }
        onDispose { map.setOnFpsChangedListener(null) }
    }

private const val TAG = "PawTraceFps"
