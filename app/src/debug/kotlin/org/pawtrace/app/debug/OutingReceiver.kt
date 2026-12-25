package org.pawtrace.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.app.world.CollarWorld
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import javax.inject.Inject
import javax.inject.Provider

/**
 * Starts an outing from the computer, to test what Android does with the app in the background
 * (`docs/testing/android-background.md`):
 *
 * ```
 * adb shell am broadcast -n org.pawtrace.app/.debug.OutingReceiver --es host 10.0.2.2 --ei port 4403
 * adb shell am broadcast -n org.pawtrace.app/.debug.OutingReceiver --ez start true
 * adb shell am broadcast -n org.pawtrace.app/.debug.OutingReceiver --ez finish true
 * ```
 *
 * With `start`, it goes with the gateway that the app already has. The result is how many places of the user the
 * active outing has.
 */
@AndroidEntryPoint
class OutingReceiver : BroadcastReceiver() {
    @Inject
    lateinit var collars: Provider<CollarWorld>

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var clock: Clock

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        scope.launch {
            val storage = collars.get().world.storage
            val active = storage.outings.active.first()
            val host = intent.getStringExtra("host")
            if (host != null) {
                settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.COLLARS)
                val target = GatewayTarget.Tcp(host, intent.getIntExtra("port", 0))
                storage.gateways.save(Gateway(GatewayId("debug"), "Debug", target, isDefault = true))
            }
            if (active == null && (host != null || intent.getBooleanExtra("start", false))) {
                storage.outings.start(Outing(OutingId(clock.now().toString()), "Debug", clock.now()))
            }
            if (active != null &&
                intent.getBooleanExtra("finish", false)
            ) {
                storage.outings.finish(active.id, clock.now())
            }
            active?.let {
                pending.resultCode =
                    storage.userTracks
                        .ofOuting(it.id)
                        .first()
                        .size
            }
            pending.finish()
        }
    }
}
