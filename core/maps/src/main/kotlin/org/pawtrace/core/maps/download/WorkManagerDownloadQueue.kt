package org.pawtrace.core.maps.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.await
import androidx.work.workDataOf
import org.pawtrace.core.domain.map.MapDownloadQueue
import org.pawtrace.core.model.RegionId
import java.util.concurrent.TimeUnit

/**
 * Leaves the downloads to WorkManager as ordinary jobs, which need no permission. Android can stop one after ten
 * minutes, and then it goes on in another (ADR-012).
 */
class WorkManagerDownloadQueue(
    private val context: Context,
) : MapDownloadQueue {
    /** Not before it is needed, because it opens its database. */
    private val works by lazy { WorkManager.getInstance(context) }

    override suspend fun add(
        id: RegionId,
        isUrgent: Boolean,
    ) {
        val constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
        val request =
            OneTimeWorkRequestBuilder<MapDownloadWorker>()
                .setInputData(workDataOf(MapDownloadWorker.REGION to id.value))
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.DEFAULT_BACKOFF_DELAY_MILLIS,
                    TimeUnit.MILLISECONDS,
                ).build()
        val policy = if (isUrgent) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        works.enqueueUniqueWork(nameOf(id), policy, request).await()
        MapDownloadWatch.start(works, constraints)
    }

    override suspend fun remove(id: RegionId) {
        works.cancelUniqueWork(nameOf(id)).await()
    }

    internal companion object {
        fun nameOf(id: RegionId) = "map-${id.value}"
    }
}
