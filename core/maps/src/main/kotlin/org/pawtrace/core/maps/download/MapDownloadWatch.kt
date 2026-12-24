package org.pawtrace.core.maps.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest.Companion.MIN_PERIODIC_INTERVAL_MILLIS
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Starts the app from time to time while there are downloads. If Android kills the app during a job that it had
 * already repeated, WorkManager does not have another one, and the download would wait until the user opens the
 * app. When the app starts for any reason, WorkManager goes on with what it left (ADR-012).
 */
class MapDownloadWatch(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val works = WorkManager.getInstance(applicationContext)
        val downloads = works.getWorkInfosByTagFlow(MapDownloadWorker::class.java.name).first()
        if (downloads.all { it.state.isFinished }) works.cancelUniqueWork(NAME)
        return Result.success()
    }

    internal companion object {
        const val NAME = "map-watch"

        suspend fun start(
            works: WorkManager,
            constraints: Constraints,
        ) {
            val request =
                PeriodicWorkRequestBuilder<MapDownloadWatch>(MIN_PERIODIC_INTERVAL_MILLIS, TimeUnit.MILLISECONDS)
                    .setInitialDelay(MIN_PERIODIC_INTERVAL_MILLIS, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .build()
            works.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request).await()
        }
    }
}
