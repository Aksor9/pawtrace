package org.pawtrace.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import javax.inject.Inject

/**
 * Opens another scenario of the demo from the computer, for the frame rate with a hundred animals
 * (`docs/testing/hardware-checklist.md`):
 *
 * ```
 * adb shell am broadcast -n org.pawtrace.app/.debug.DemoReceiver --es scenario herd-100
 * ```
 */
@AndroidEntryPoint
class DemoReceiver : BroadcastReceiver() {
    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val scenario = intent.getStringExtra("scenario") ?: return
        val pending = goAsync()
        scope.launch {
            settings.set(Defaults.DEMO_SCENARIO, scenario)
            settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.SIMULATOR)
            pending.finish()
        }
    }
}
