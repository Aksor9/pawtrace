package org.pawtrace.core.mesh.transport

import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.domain.mesh.ConnectionFailure

/**
 * Since Android 17, an app needs a permission to reach other devices in its Wi-Fi network (ADR-011). Without
 * it the connection waits until its limit of time, as if the node were off, so the app looks at it before.
 */
internal class LocalNetwork(
    private val context: Context,
) {
    fun blocker(): Flow<ConnectionFailure?> =
        context.watching { ConnectionFailure.LOCAL_NETWORK_NOT_ALLOWED.takeUnless { isAllowed() } }

    private fun isAllowed() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
            context.checkSelfPermission(ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
}
