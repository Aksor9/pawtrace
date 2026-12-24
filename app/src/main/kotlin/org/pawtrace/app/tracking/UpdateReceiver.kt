package org.pawtrace.app.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.pawtrace.app.AppScope
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** An update closes the app. If it was in the middle of an outing, the tracking goes on (REV-19). */
@AndroidEntryPoint
class UpdateReceiver : BroadcastReceiver() {
    @Inject
    lateinit var tracking: CollarTracking

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        scope.launch {
            val work = launch { tracking.resume() }
            // On a slow phone the work goes on after answering, and the user knows its result in any case.
            withTimeoutOrNull(TIME_TO_ANSWER) { work.join() }
            pending.finish()
        }
    }

    private companion object {
        /** Android gives ten seconds to a receiver. */
        val TIME_TO_ANSWER = 8.seconds
    }
}
