package org.pawtrace.app.tracking

import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Whether the user sees any screen of the app, from the lifecycle of the whole [process]. */
class AppVisibility(
    private val process: Lifecycle,
) {
    val isVisible: Flow<Boolean> = process.currentStateFlow.map { it.isOnScreen }.distinctUntilChanged()

    val isVisibleNow: Boolean get() = process.currentStateFlow.value.isOnScreen

    private val Lifecycle.State.isOnScreen get() = isAtLeast(Lifecycle.State.STARTED)
}
