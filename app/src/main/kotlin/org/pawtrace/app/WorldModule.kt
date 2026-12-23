package org.pawtrace.app

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.location.PhoneHeadingSource
import org.pawtrace.core.location.PhoneLocationSource
import javax.inject.Singleton

/** Joins the ports with their adapters. Nobody else in the app knows both. */
@Module
@InstallIn(SingletonComponent::class)
object WorldModule {
    @Provides
    @Singleton
    fun storage(
        @ApplicationContext context: Context,
        dispatchers: DispatcherProvider,
    ): PawTraceStorage = PawTraceStorage.open(context, dispatchers.io)

    @Provides
    @Singleton
    fun phoneLocations(
        @ApplicationContext context: Context,
    ): PhoneLocationSource = PhoneLocationSource(context)

    @Provides
    @Singleton
    fun headings(
        @ApplicationContext context: Context,
        locations: PhoneLocationSource,
        clock: Clock,
    ): HeadingSource = PhoneHeadingSource(context, locations, clock)

    @Provides
    fun locations(phone: PhoneLocationSource): LocationSource = phone

    @Provides
    @Singleton
    fun gateway(): MeshGateway = NoGateway

    @Provides
    fun outings(storage: PawTraceStorage): OutingRepository = storage.outings

    @Provides
    fun statusMonitor(
        storage: PawTraceStorage,
        settings: SettingsRepository,
        clock: Clock,
    ): SubjectStatusMonitor =
        with(storage) { SubjectStatusMonitor(subjects, nodes, positions, alerts, settings, clock) }

    @Provides
    fun tracks(
        storage: PawTraceStorage,
        settings: SettingsRepository,
        clock: Clock,
    ): SubjectTracks = with(storage) { SubjectTracks(subjects, positions, settings, clock) }
}
