package org.pawtrace.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import org.pawtrace.app.AppScope
import org.pawtrace.app.finishAfter
import javax.inject.Inject

/** The button of an alert that says that the user has seen it (RF-ALR-09). */
@AndroidEntryPoint
class AcknowledgeReceiver : BroadcastReceiver() {
    @Inject
    lateinit var actions: AlertActions

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val id = AppAlertIntents.alertOf(intent) ?: return
        goAsync().finishAfter(scope) { actions.acknowledge(id) }
    }
}
