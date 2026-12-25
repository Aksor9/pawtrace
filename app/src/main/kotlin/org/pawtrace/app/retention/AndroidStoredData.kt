package org.pawtrace.app.retention

import android.app.ActivityManager
import android.content.Context
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.retention.StoredData
import javax.inject.Inject

/**
 * Like "Clear storage" in the settings of Android, which also takes the keys of the Keystore, the permissions,
 * the scheduled work and the notifications. So nothing stays because someone forgot to add it to a list.
 */
class AndroidStoredData
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : StoredData {
        /** Android closes the app as soon as it accepts. */
        override suspend fun eraseAll(): AppResult<Unit> =
            if (context.getSystemService<ActivityManager>()?.clearApplicationUserData() == true) {
                AppResult.Ok(Unit)
            } else {
                AppResult.Err(AppError.Storage("erase"))
            }
    }
