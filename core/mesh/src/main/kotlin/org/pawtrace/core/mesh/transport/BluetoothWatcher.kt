package org.pawtrace.core.mesh.transport

import android.app.Activity
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** What [read] says now, and after each change that [BluetoothWatcher] sees. It never ends. */
internal fun <T> Context.watching(read: () -> T): Flow<T> =
    callbackFlow {
        val watcher = BluetoothWatcher { trySend(read()) }
        watcher.start(this@watching)
        send(read())
        awaitClose { watcher.stop(this@watching) }
    }.conflate().distinctUntilChanged()

/**
 * Calls [onChange] when Bluetooth turns on or off, and when the user comes back to the app: Android does
 * not say that a permission was given, but it is always given in another screen.
 */
internal class BluetoothWatcher(
    private val onChange: () -> Unit,
) : BroadcastReceiver(),
    Application.ActivityLifecycleCallbacks {
    fun start(context: Context) {
        context.registerReceiver(this, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        context.app?.registerActivityLifecycleCallbacks(this)
    }

    fun stop(context: Context) {
        context.unregisterReceiver(this)
        context.app?.unregisterActivityLifecycleCallbacks(this)
    }

    private val Context.app get() = applicationContext as? Application

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = onChange()

    override fun onActivityResumed(activity: Activity) = onChange()

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
