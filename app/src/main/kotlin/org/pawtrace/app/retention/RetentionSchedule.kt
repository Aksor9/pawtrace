package org.pawtrace.app.retention

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Asks Android for a moment each day, which is the unit of the settings (SDD §10.4). */
class RetentionSchedule
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /** Does nothing if it was already asked for. */
        suspend fun start() {
            val request =
                PeriodicWorkRequestBuilder<RetentionWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    // An outing takes hours.
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.HOURS)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
                .await()
        }

        internal companion object {
            const val NAME = "retention"
        }
    }
