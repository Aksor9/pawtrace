package org.pawtrace.app.retention

import androidx.work.DelegatingWorkerFactory
import androidx.work.WorkerFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.retention.DataRetention
import org.pawtrace.core.maps.download.MapDownloadWorker

@Module
@InstallIn(SingletonComponent::class)
object RetentionModule {
    /** Of what is real. A demo forgets everything when it ends. */
    @Provides
    fun retention(
        storage: PawTraceStorage,
        settings: SettingsRepository,
        clock: Clock,
    ): DataRetention = DataRetention(storage.oldRecords, storage.outings, settings, clock)

    /** All the work that the app does in the background without a service. */
    @Provides
    fun workers(
        maps: MapDownloadWorker.Factory,
        retention: RetentionWorker.Factory,
    ): WorkerFactory =
        DelegatingWorkerFactory().apply {
            addFactory(maps)
            addFactory(retention)
        }
}
