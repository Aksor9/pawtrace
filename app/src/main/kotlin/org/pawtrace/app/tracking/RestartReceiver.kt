package org.pawtrace.app.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import org.pawtrace.app.AppScope
import org.pawtrace.app.finishAfter
import javax.inject.Inject

/**
 * An update closes the app, and so does restarting the phone. If it was in the middle of an outing, the
 * tracking goes on (REV-19, ADR-011).
 */
@AndroidEntryPoint
class RestartReceiver : BroadcastReceiver() {
    @Inject
    lateinit var tracking: CollarTracking

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in ACTIONS) return
        goAsync().finishAfter(scope, tracking::resume)
    }

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_BOOT_COMPLETED)
    }
}
