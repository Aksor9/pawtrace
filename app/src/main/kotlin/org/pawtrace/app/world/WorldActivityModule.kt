package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.activity.RouteBook
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.outing.OutingJournal
import org.pawtrace.core.domain.range.RangeBook
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.SettingsRepository

/** What the animals and the user did in the current [World]. As in [WorldModule], nothing can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldActivityModule {
    @Provides
    fun activities(worlds: Worlds): ActivityRepository = worlds.current.storage.activities

    @Provides
    fun liveActivity(
        worlds: Worlds,
        terrain: Terrain,
        settings: SettingsRepository,
        clock: Clock,
    ): LiveActivity =
        with(worlds.current.storage) {
            LiveActivity(outings, positions, userTracks, subjects, terrain, settings, clock)
        }

    @Provides
    fun outingJournal(
        worlds: Worlds,
        live: LiveActivity,
        clock: Clock,
    ): OutingJournal =
        with(worlds.current.storage) { OutingJournal(outings, subjects, activities, live, alerts, clock) }

    @Provides
    fun routeBook(
        worlds: Worlds,
        terrain: Terrain,
        settings: SettingsRepository,
        clock: Clock,
    ): RouteBook =
        with(worlds.current.storage) { RouteBook(outings, positions, userTracks, subjects, terrain, settings, clock) }

    @Provides
    fun rangeBook(
        worlds: Worlds,
        settings: SettingsRepository,
    ): RangeBook = with(worlds.current.storage) { RangeBook(outings, positions, userTracks, subjects, settings) }
}
