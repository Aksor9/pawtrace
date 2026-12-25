package org.pawtrace.app.retention

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.retention.DataRetention
import javax.inject.Inject
import javax.inject.Provider

/** Deletes the old records, also with the app closed. If it cannot now, it tries again later. */
class RetentionWorker(
    context: Context,
    parameters: WorkerParameters,
    private val retention: DataRetention,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if (retention.run() == AppResult.Ok(true)) Result.success() else Result.retry()

    /** For the configuration of WorkManager, which does not know how to create these workers. */
    class Factory
        @Inject
        constructor(
            private val retention: Provider<DataRetention>,
        ) : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker? =
                if (workerClassName == RetentionWorker::class.java.name) {
                    RetentionWorker(appContext, workerParameters, retention.get())
                } else {
                    null
                }
        }
}
