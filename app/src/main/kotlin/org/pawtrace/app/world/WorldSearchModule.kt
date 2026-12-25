package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.search.FasterCosts
import org.pawtrace.core.domain.search.FoundAnimals
import org.pawtrace.core.domain.search.SearchAssistant
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator

/** What asks something of the collars of the current [World]. As in [WorldModule], nothing can be a singleton. */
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
    fun fasterCosts(
        worlds: Worlds,
        hardware: HardwareRegistry,
        protocol: ProtocolProfile,
        settings: SettingsRepository,
        clock: Clock,
    ): FasterCosts =
        with(worlds.current) {
            FasterCosts(storage.animals(settings), storage.telemetry, gateway, hardware, protocol, settings, clock)
        }

    @Provides
    fun searchAssistant(
        worlds: Worlds,
        costs: FasterCosts,
        settings: SettingsRepository,
    ): SearchAssistant = SearchAssistant(worlds.current.searchMode(settings), costs, settings)

    @Provides
    fun outingMode(
        worlds: Worlds,
        costs: FasterCosts,
        settings: SettingsRepository,
    ): OutingMode =
        with(worlds.current) { OutingMode(storage.subjects, storage.nodes, orders.intervals, costs, settings) }

    @Provides
    fun foundAnimals(
        worlds: Worlds,
        collars: CollarControl,
        alerts: AlertRepository,
        clock: Clock,
    ): FoundAnimals = FoundAnimals(collars, worlds.current.orders.intervals, alerts, clock)
}
