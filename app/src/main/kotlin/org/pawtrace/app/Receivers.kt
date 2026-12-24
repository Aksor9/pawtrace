package org.pawtrace.app

import android.content.BroadcastReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Does the [work] of a receiver. On a slow phone it goes on after answering, because Android gives only ten
 * seconds.
 */
internal fun BroadcastReceiver.PendingResult.finishAfter(
    scope: CoroutineScope,
    work: suspend () -> Unit,
) {
    scope.launch {
        val job = launch { work() }
        withTimeoutOrNull(TIME_TO_ANSWER) { job.join() }
        finish()
    }
}

private val TIME_TO_ANSWER = 8.seconds
