package org.pawtrace.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import org.pawtrace.app.AppScope
import org.pawtrace.app.R
import org.pawtrace.app.finishAfter
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.designsystem.format.message
import javax.inject.Inject

/**
 * The button of an alert that asks the collar where it is (RF-ACT-01). The notification stays, so a short
 * message says that somebody has listened.
 */
@AndroidEntryPoint
class RequestPositionReceiver : BroadcastReceiver() {
    @Inject
    lateinit var actions: AlertActions

    @Inject
    lateinit var dispatchers: DispatcherProvider

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val id = AppAlertIntents.animalOf(intent) ?: return
        goAsync().finishAfter(scope) {
            val text =
                when (val result = actions.requestPosition(id)) {
                    is AppResult.Ok -> R.string.position_requested
                    is AppResult.Err -> result.error.message
                }
            withContext(dispatchers.main) { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
        }
    }
}
