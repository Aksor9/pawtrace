package org.pawtrace.e2e

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock

/** Takes the place of the GPS of the phone. The app under test cannot see the difference. */
class MockGps(
    context: Context,
) : AutoCloseable {
    private val manager = checkNotNull(context.getSystemService(LocationManager::class.java))

    /** The one that the app uses in each version of Android (ADR-007). */
    private val provider =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            LocationManager.FUSED_PROVIDER
        } else {
            LocationManager.GPS_PROVIDER
        }

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.addTestProvider(provider, ProviderProperties.Builder().setHasSatelliteRequirement(true).build())
        } else {
            // The network, the cells and the cost are for others. The last two numbers are the power and the accuracy.
            @Suppress("DEPRECATION", "WrongConstant")
            manager.addTestProvider(provider, false, true, false, false, true, true, true, 1, 1)
        }
        manager.setTestProviderEnabled(provider, true)
    }

    /** In degrees. A location needs the real time, because Android discards the old ones. */
    @Suppress("NoSystemTime")
    fun moveTo(
        latitude: Double,
        longitude: Double,
    ) = manager.setTestProviderLocation(
        provider,
        Location(provider).also {
            it.latitude = latitude
            it.longitude = longitude
            it.accuracy = ACCURACY_M
            it.time = System.currentTimeMillis()
            it.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        },
    )

    override fun close() = manager.removeTestProvider(provider)

    private companion object {
        const val ACCURACY_M = 5f
    }
}
