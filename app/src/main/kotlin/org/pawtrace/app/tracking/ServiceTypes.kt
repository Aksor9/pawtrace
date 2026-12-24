package org.pawtrace.app.tracking

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.os.Build
import kotlin.time.Instant

/**
 * What the service can do now, as a mask of the types that it declares. Since Android 14, one type without
 * its permission makes the whole service fail, and the location needs the app on screen when it starts.
 * Nothing at all is 0, and then the service can not start.
 */
internal fun Context.serviceTypes(isVisible: Boolean): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return DEVICE or LOCATION
    val hasLocation = isGranted(ACCESS_FINE_LOCATION) || isGranted(ACCESS_COARSE_LOCATION)
    val isLocationOn = getSystemService(LocationManager::class.java).isLocationEnabled
    val device = if (isGranted(BLUETOOTH_CONNECT)) DEVICE else 0
    val location = if (isVisible && hasLocation && isLocationOn) LOCATION else 0
    return device or location
}

/** When the last process of the app ended, since Android 11. */
internal fun Context.lastExit(): Instant? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val exits = getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1)
    return exits.firstOrNull()?.let { Instant.fromEpochMilliseconds(it.timestamp) }
}

private const val DEVICE = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
private const val LOCATION = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION

private fun Context.isGranted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
