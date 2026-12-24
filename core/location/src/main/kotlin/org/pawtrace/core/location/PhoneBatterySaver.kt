package org.pawtrace.core.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import org.pawtrace.core.domain.device.BatterySaver

/** Battery saver of Android. It is here because what the app saves is the GPS. */
public class PhoneBatterySaver(
    private val context: Context,
) : BatterySaver {
    private val power = checkNotNull(context.getSystemService(PowerManager::class.java))

    override val isOn: Flow<Boolean> =
        callbackFlow {
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) {
                        trySend(power.isPowerSaveMode)
                    }
                }
            context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            trySend(power.isPowerSaveMode)
            awaitClose { context.unregisterReceiver(receiver) }
        }.conflate().distinctUntilChanged()
}
