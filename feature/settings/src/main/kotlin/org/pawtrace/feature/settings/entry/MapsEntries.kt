package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val MapsEntries =
    listOf(
        SettingEntry(Defaults.MAPS_MAX_STORAGE_MB, R.string.set_maps_max_storage_mb, Measure.MEGABYTES, isBasic = true),
        SettingEntry(
            Defaults.MAPS_UPDATE_AFTER_DAYS,
            R.string.set_maps_update_after_days,
            Measure.DAYS,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.MAPS_DEFAULT_RADIUS_KM,
            R.string.set_maps_default_radius_km,
            Measure.KILOMETERS,
            isBasic = true,
        ),
        SettingEntry(Defaults.MAPS_DEFAULT_MAX_ZOOM, R.string.set_maps_default_max_zoom),
        SettingEntry(Defaults.MAPS_OWN_SOURCE_MAX_ZOOM, R.string.set_maps_own_source_max_zoom),
        SettingEntry(Defaults.MAPS_OVERVIEW_ZOOM, R.string.set_maps_overview_zoom),
        SettingEntry(Defaults.MAPS_FREE_SPACE_MARGIN_MB, R.string.set_maps_free_space_margin_mb, Measure.MEGABYTES),
        SettingEntry(Defaults.MAPS_DOWNLOAD_CONCURRENCY, R.string.set_maps_download_concurrency),
        SettingEntry(Defaults.MAPS_TYPICAL_TILE_BYTES, R.string.set_maps_typical_tile_bytes, Measure.BYTES),
        SettingEntry(Defaults.MAPS_CATALOG_URL, R.string.set_maps_catalog_url),
    )
