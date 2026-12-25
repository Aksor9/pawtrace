package org.pawtrace.core.location

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.UserLocation
import kotlin.time.Instant

/**
 * Location with the `LocationManager` of Android (ADR-007): its own fused provider since Android 12, and
 * the GPS on earlier versions or if the phone has no fused provider.
 */
public class PhoneLocationSource(
    private val context: Context,
) : LocationSource {
    private val manager = checkNotNull(context.getSystemService(LocationManager::class.java))

    /** How high the sea level is above the ellipsoid here. In a day of walking it changes less than a GPS can tell. */
    @Volatile
    private var geoidM: Double? = null

    private val provider: String
        get() =
            LocationManager.FUSED_PROVIDER.takeIf {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it in manager.allProviders
            } ?: LocationManager.GPS_PROVIDER

    override val availability: Flow<LocationAvailability> =
        callbackFlow {
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) {
                        trySend(currentAvailability())
                    }
                }
            context.registerReceiver(receiver, IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION))
            trySend(currentAvailability())
            awaitClose { context.unregisterReceiver(receiver) }
        }.conflate().distinctUntilChanged()

    // The permission is checked in hasPermission, where Lint does not see it.
    @SuppressLint("MissingPermission")
    override fun locations(pace: LocationPace): Flow<UserLocation> =
        callbackFlow {
            // Before Android 11 the other methods of the listener are abstract, and an object without them crashes.
            val listener =
                object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        trySend(location.toUserLocation(geoidM))
                    }

                    override fun onProviderEnabled(provider: String) = Unit

                    override fun onProviderDisabled(provider: String) = Unit

                    @Deprecated("Android 10 and later never call it")
                    override fun onStatusChanged(
                        provider: String?,
                        status: Int,
                        extras: Bundle?,
                    ) = Unit
                }
            if (hasPermission() && provider in manager.allProviders) {
                manager.request(provider, pace, listener)
            } else {
                close()
            }
            val sentences = OnNmeaMessageListener { sentence, _ -> geoidSeparationM(sentence)?.let { geoidM = it } }
            if (needsGeoid && hasPermission()) manager.addNmeaListener(sentences, Handler(Looper.getMainLooper()))
            awaitClose {
                manager.removeUpdates(listener)
                manager.removeNmeaListener(sentences)
            }
        }.conflate()

    /** The last place that the phone knows, without turning on the GPS. It can be hours old. */
    @SuppressLint("MissingPermission")
    public fun lastKnown(): UserLocation? =
        if (hasPermission()) {
            manager.allProviders
                .mapNotNull(manager::getLastKnownLocation)
                .maxByOrNull { it.elapsedRealtimeNanos }
                ?.toUserLocation(geoidM)
        } else {
            null
        }

    private fun currentAvailability(): LocationAvailability =
        when {
            !hasPermission() -> LocationAvailability.NO_PERMISSION
            provider !in manager.allProviders || !manager.isProviderEnabled(provider) -> LocationAvailability.TURNED_OFF
            else -> LocationAvailability.AVAILABLE
        }

    private fun hasPermission() = context.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
}

@SuppressLint("MissingPermission")
private fun LocationManager.request(
    provider: String,
    pace: LocationPace,
    listener: LocationListener,
) {
    val intervalMs = pace.interval.inWholeMilliseconds
    val minDistanceM = pace.minDistanceM.toFloat()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Without asking for it, the fused provider saves energy by not turning on the GPS.
        val request =
            LocationRequest
                .Builder(intervalMs)
                .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                .setMinUpdateDistanceMeters(minDistanceM)
                .build()
        requestLocationUpdates(provider, request, Runnable::run, listener)
    } else {
        requestLocationUpdates(provider, intervalMs, minDistanceM, listener, Looper.getMainLooper())
    }
}

/** Later versions of Android know the sea level themselves. */
private val needsGeoid = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE

internal fun Location.toUserLocation(geoidM: Double? = null): UserLocation =
    UserLocation(
        position = LatLonE7.ofDegrees(latitude, longitude),
        time = Instant.fromEpochMilliseconds(time),
        accuracyM = accuracy.toDouble().takeIf { hasAccuracy() },
        altitudeM = seaLevelAltitudeM(geoidM),
        speedMps = speed.toDouble().takeIf { hasSpeed() },
    )

/**
 * `altitude` is above the ellipsoid, about 50 m more than above the sea in the Pyrenees, while collars
 * and maps use the sea level. Without knowing the difference, nothing is better than wrong.
 */
private fun Location.seaLevelAltitudeM(geoidM: Double?): Double? =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasMslAltitude() -> mslAltitudeMeters
        geoidM != null && hasAltitude() -> altitude - geoidM
        else -> null
    }
