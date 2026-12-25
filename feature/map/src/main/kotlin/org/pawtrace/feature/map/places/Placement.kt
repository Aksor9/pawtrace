package org.pawtrace.feature.map.places

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** Whether the map already looks at the place, and whether the user has moved it since then. */
@Stable
internal class Placement(
    isStarted: Boolean = false,
    isMoved: Boolean = false,
) {
    var isStarted by mutableStateOf(isStarted)
    var isMoved by mutableStateOf(isMoved)

    companion object {
        val Saver: Saver<Placement, Any> =
            listSaver(save = { listOf(it.isStarted, it.isMoved) }, restore = { (a, b) -> Placement(a, b) })
    }
}

@Composable
internal fun rememberPlacement(): Placement = rememberSaveable(saver = Placement.Saver) { Placement() }
