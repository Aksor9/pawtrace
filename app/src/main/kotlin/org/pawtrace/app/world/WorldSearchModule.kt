package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.search.FoundAnimals
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator

/** What goes after one animal in the current [World]. As in [WorldModule], nothing can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldSearchModule {
    @Provides
    fun collarControl(
        worlds: Worlds,
        hardware: HardwareRegistry,
        clock: Clock,
    ): CollarControl = worlds.current.collars(hardware, clock)

    @Provides
    fun animalSearch(
        monitor: SubjectStatusMonitor,
        tracks: SubjectTracks,
        locator: UserLocator,
        collars: CollarControl,
        gateway: MeshGateway,
        settings: SettingsRepository,
        clock: Clock,
    ): AnimalSearch = AnimalSearch(monitor, tracks, locator, collars, gateway, settings, clock)

    @Provides
    fun foundAnimals(
        worlds: Worlds,
        collars: CollarControl,
        alerts: AlertRepository,
        clock: Clock,
    ): FoundAnimals = FoundAnimals(collars, worlds.current.orders.intervals, alerts, clock)
}
