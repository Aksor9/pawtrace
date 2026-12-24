package org.pawtrace.core.maps.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pawtrace.core.domain.map.MapDownloadNotices
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.map.isPending
import org.pawtrace.core.model.RegionId
import kotlin.time.Duration.Companion.seconds

/** Downloads one region while Android lets it, also with the app closed. The next time, it goes on. */
class MapDownloadWorker internal constructor(
    context: Context,
    parameters: WorkerParameters,
    private val download: RegionDownload,
    private val notices: MapDownloadNotices,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(REGION)?.let(::RegionId) ?: return Result.failure()
        val region = withNotice(id) { download.run(id) }
        region?.let(notices::ended)
        return if (region?.isPending == true) Result.retry() else Result.success()
    }

    private suspend fun <T> withNotice(
        id: RegionId,
        work: suspend () -> T,
    ): T =
        coroutineScope {
            val notice =
                launch {
                    download.current.mapNotNull { now -> now?.takeIf { it.region.id == id } }.conflate().collect {
                        notices.downloading(it)
                        // Android ignores those that change too often.
                        delay(1.seconds)
                    }
                }
            try {
                work()
            } finally {
                withContext(NonCancellable) { notice.cancelAndJoin() }
                notices.stopped()
            }
        }

    /** For the configuration of WorkManager, which does not know how to create these workers. */
    class Factory(
        private val download: () -> RegionDownload,
        private val notices: () -> MapDownloadNotices,
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker? =
            if (workerClassName == MapDownloadWorker::class.java.name) {
                MapDownloadWorker(appContext, workerParameters, download(), notices())
            } else {
                null
            }
    }

    internal companion object {
        const val REGION = "region"
    }
}
