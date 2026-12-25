package org.pawtrace.core.domain.settings

import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioPreset

/**
 * Every setting of the app with its default value and range: SDD Appendix A, as changed by §20.8.
 *
 * This is the only place where these numbers may appear (detekt rule `NoMagicSettings`). Values that
 * a user can choose are read from [AppSettings], never from [Setting.default].
 */
public object Defaults {
    private val registered = mutableListOf<Setting<*>>()

    /** All the settings, in the order of the settings screen. */
    public val all: List<Setting<*>> get() = registered

    // Demo mode
    public val DEMO_ANIMAL_SOURCE: ChoiceSetting<AnimalSource> = choice("demo.animalSource", AnimalSource.UNDECIDED)
    public val DEMO_SCENARIO: IdSetting = register(IdSetting("demo.scenario", "demo"))

    // Interface
    public val UI_UNITS: ChoiceSetting<Units> = choice("ui.units", Units.METRIC)
    public val UI_COORDINATE_FORMAT: ChoiceSetting<CoordinateFormat> =
        choice("ui.coordinateFormat", CoordinateFormat.DECIMAL)
    public val UI_THEME: ChoiceSetting<ThemeMode> = choice("ui.theme", ThemeMode.SYSTEM)
    public val UI_LANGUAGE: ChoiceSetting<AppLanguage> = choice("ui.language", AppLanguage.SYSTEM)
    public val UI_KEEP_SCREEN_ON: ToggleSetting = toggle("ui.keepScreenOn", false)
    public val UI_DOMINANT_HAND: ChoiceSetting<Hand> = choice("ui.dominantHand", Hand.RIGHT)
    public val UI_NODES_HEARD_WITHIN_MIN: IntSetting = int("ui.nodesHeardWithinMin", 60, 1..1440)
    public val UI_MAP_BASE: ToggleSetting = toggle("ui.mapBase", true)
    public val UI_MAP_RELIEF: ToggleSetting = toggle("ui.mapRelief", true)
    public val UI_MAP_TRACKS: ToggleSetting = toggle("ui.mapTracks", true)
    public val UI_MAP_ZONES: ToggleSetting = toggle("ui.mapZones", true)
    public val UI_MAP_MARKERS: ToggleSetting = toggle("ui.mapMarkers", true)
    public val UI_MAP_NODES: ToggleSetting = toggle("ui.mapNodes", false)
    public val UI_REPLAY_SPEED: IntSetting = int("ui.replaySpeed", 60, 15..960)
    public val UI_ADVANCED_SETTINGS: ToggleSetting = toggle("ui.advancedSettings", false)
    public val UI_SETUP_DONE: ToggleSetting = toggle("ui.setupDone", false)
    public val UI_USAGE_PROFILE: ChoiceSetting<UsageProfile> = choice("ui.usageProfile", UsageProfile.CUSTOM)
    public val UI_USAGE_PROFILE_BEFORE: MemoSetting = register(MemoSetting("ui.usageProfileBefore"))

    // Connection
    public val CONN_SCAN_TIMEOUT_SEC: IntSetting = int("conn.scanTimeoutSec", 15, 5..60)
    public val CONN_RECONNECT_MIN_DELAY_MS: IntSetting = int("conn.reconnect.minDelayMs", 1000, 250..10_000)
    public val CONN_RECONNECT_MAX_DELAY_MS: IntSetting = int("conn.reconnect.maxDelayMs", 20_000, 5000..600_000)
    public val CONN_RECONNECT_FACTOR: DecimalSetting = decimal("conn.reconnect.factor", 2.0, 1.1..4.0)
    public val CONN_RECONNECT_JITTER: DecimalSetting = decimal("conn.reconnect.jitter", 0.2, 0.0..0.5)
    public val CONN_KEEP_SERVICE_OUTSIDE_OUTINGS: ToggleSetting = toggle("conn.keepServiceOutsideOutings", false)

    // Location
    public val LOC_USE_GATEWAY_GPS: ChoiceSetting<GatewayGpsUse> = choice("loc.useGatewayGps", GatewayGpsUse.AUTOMATIC)
    public val LOC_MAP_INTERVAL_SEC: IntSetting = int("loc.mapIntervalSec", 5, 1..60)
    public val LOC_NAVIGATION_INTERVAL_SEC: IntSetting = int("loc.navigationIntervalSec", 1, 1..10)

    // Freshness
    public val FRESH_EXPECTED_INTERVAL_SEC: IntSetting =
        int("fresh.expectedIntervalSec", 60, 10..86_400, OverrideLevel.ANIMAL)
    public val FRESH_LIVE_FACTOR: DecimalSetting = decimal("fresh.liveFactor", 1.5, 1.0..5.0)
    public val FRESH_TICK_SEC: IntSetting = int("fresh.tickSec", 10, 1..60)
    public val FRESH_STALE_AFTER_INTERVALS: IntSetting =
        int("fresh.staleAfterIntervals", 5, 2..50, OverrideLevel.ANIMAL)
    public val FRESH_LOST_AFTER_INTERVALS: IntSetting =
        int("fresh.lostAfterIntervals", 15, 3..200, OverrideLevel.ANIMAL)
    public val FRESH_MIN_STALE_AFTER_SEC: IntSetting = int("fresh.minStaleAfterSec", 60, 15..3600)
    public val FRESH_MIN_LOST_AFTER_SEC: IntSetting = int("fresh.minLostAfterSec", 180, 60..86_400)
    public val FRESH_OBSERVED_INTERVAL_FIXES: IntSetting = int("fresh.observedIntervalFixes", 10, 3..100)

    // Positions
    public val POS_TIME_SKEW_TOLERANCE_SEC: IntSetting = int("pos.timeSkewToleranceSec", 600, 30..3600)
    public val POS_DEDUP_WINDOW_SEC: IntSetting = int("pos.dedupWindowSec", 300, 30..3600)
    public val POS_TRACK_DURATION_MIN: IntSetting = int("pos.trackDurationMin", 30, 0..720)
    public val POS_TRACK_SIMPLIFY_TOLERANCE_M: IntSetting = int("pos.trackSimplifyToleranceM", 5, 0..50)
    public val POS_UERE_M: IntSetting = int("pos.uereM", 5, 1..50)

    // Alerts
    public val ALERT_LEASH_DISTANCE_M: IntSetting = int("alert.leash.distanceM", 300, 20..20_000, OverrideLevel.ANIMAL)
    public val ALERT_LEASH_HYSTERESIS_PCT: IntSetting = int("alert.leash.hysteresisPct", 10, 0..50)
    public val ALERT_LEASH_CRITICAL_MULTIPLIER: DecimalSetting =
        decimal("alert.leash.criticalMultiplier", 1.5, 1.1..5.0)
    public val ALERT_CONFIRM_FIXES: IntSetting = int("alert.confirmFixes", 2, 1..10)
    public val ALERT_MAX_UNCERTAINTY_M: IntSetting = int("alert.maxUncertaintyM", 100, 10..1000)
    public val ALERT_LOW_BATTERY_PCT: IntSetting = int("alert.lowBatteryPct", 20, 5..50, OverrideLevel.ANIMAL)
    public val ALERT_LOW_BATTERY_HYSTERESIS_PCT: IntSetting = int("alert.lowBatteryHysteresisPct", 5, 0..20)
    public val ALERT_UNKNOWN_PACE_SILENCE_SEC: IntSetting = int("alert.unknownPaceSilenceSec", 1200, 60..86_400)
    public val ALERT_GATEWAY_DISCONNECTED_SEC: IntSetting = int("alert.gatewayDisconnectedSec", 120, 10..3600)
    public val ALERT_SNOOZE_SEC: IntSetting = int("alert.snoozeSec", 600, 60..7200)
    public val ALERT_CRITICAL_REPEAT_SEC: IntSetting = int("alert.criticalRepeatSec", 60, 15..600)
    public val ALERT_SPEED_THRESHOLD_KMH: IntSetting = int("alert.speed.thresholdKmh", 15, 3..100)
    public val ALERT_SPEED_SUSTAINED_SEC: IntSetting = int("alert.speed.sustainedSec", 60, 10..3600)
    public val ALERT_CRITICAL_FULL_SCREEN: ToggleSetting = toggle("alert.criticalFullScreen", false)
    public val ALERT_COOLDOWN_SEC: IntSetting = int("alert.cooldownSec", 300, 0..3600)
    public val ALERT_USER_POSITION_MAX_AGE_SEC: IntSetting = int("alert.userPositionMaxAgeSec", 120, 10..3600)
    public val ALERT_ZONE_RADIUS_M: IntSetting = int("alert.zone.radiusM", 200, 20..20_000)
    public val ALERT_IMMOBILE_RADIUS_M: IntSetting = int("alert.immobile.radiusM", 15, 5..200)
    public val ALERT_IMMOBILE_DURATION_MIN: IntSetting = int("alert.immobile.durationMin", 20, 5..720)
    public val ALERT_IMMOBILE_MIN_DISTANCE_FROM_USER_M: IntSetting =
        int("alert.immobile.minDistanceFromUserM", 200, 0..10_000)

    // Outings
    public val OUTING_INCLUDE_PREVIOUS_MIN: IntSetting = int("outing.includePreviousMin", 0, 0..60)

    // Commands
    public val CMD_MAX_PER_MINUTE: IntSetting = int("cmd.maxPerMinute", 6, 1..30)
    public val CMD_TIMEOUT_SEC: IntSetting = int("cmd.timeoutSec", 60, 10..600)
    public val CMD_SEARCH_MODE_INTERVAL_SEC: IntSetting = int("cmd.searchMode.intervalSec", 15, 5..120)
    public val CMD_SEARCH_MODE_MAX_DURATION_MIN: IntSetting = int("cmd.searchMode.maxDurationMin", 30, 5..240)
    public val CMD_SEARCH_MODE_AUTO_ON_CRITICAL: ChoiceSetting<AutoSearch> =
        choice("cmd.searchMode.autoOnCritical", AutoSearch.ASK)
    public val CMD_SEARCH_MODE_EXPLAINED: ToggleSetting = toggle("cmd.searchMode.explained", false)
    public val CMD_OUTING_MODE_ENABLED: ToggleSetting = toggle("cmd.outingMode.enabled", false, OverrideLevel.ANIMAL)
    public val CMD_OUTING_MODE_INTERVAL_SEC: IntSetting = int("cmd.outingMode.intervalSec", 30, 10..300)
    public val CMD_INTERVAL_RESTORE_RETRY_SEC: IntSetting = int("cmd.intervalRestoreRetrySec", 60, 10..600)
    public val CMD_INTERVAL_RESTORE_MAX_RETRIES: IntSetting = int("cmd.intervalRestoreMaxRetries", 5, 1..20)
    public val CMD_OUTING_MODE_GPS_UPDATE_INTERVAL_SEC: IntSetting =
        int("cmd.outingMode.gpsUpdateIntervalSec", 15, 5..300)
    public val CMD_SEARCH_MODE_GPS_UPDATE_INTERVAL_SEC: IntSetting =
        int("cmd.searchMode.gpsUpdateIntervalSec", 5, 1..120)

    // Search
    public val SEARCH_BATTERY_TREND_MIN_HOURS: IntSetting = int("search.batteryTrendMinHours", 1, 1..24)
    public val SEARCH_BATTERY_TREND_MAX_HOURS: IntSetting = int("search.batteryTrendMaxHours", 12, 2..72)
    public val SEARCH_NEAR_DISTANCE_M: IntSetting = int("search.nearDistanceM", 100, 20..1000)
    public val SEARCH_SILENCE_MIN: IntSetting = int("search.silenceMin", 5, 1..60)
    public val SEARCH_MOVEMENT_MIN_FIXES: IntSetting = int("search.movementMinFixes", 3, 3..10)
    public val SEARCH_SIGNAL_PACKETS: IntSetting = int("search.signalPackets", 3, 2..10)
    public val SEARCH_SIGNAL_TREND_DB: IntSetting = int("search.signalTrendDb", 3, 1..20)
    public val SEARCH_SIGNAL_WEAK_DBM: IntSetting = int("search.signalWeakDbm", -130, -150..-100)
    public val SEARCH_SIGNAL_STRONG_DBM: IntSetting = int("search.signalStrongDbm", -80, -95..-30)

    // Maps
    // The app comes with a copy, so it does not need this address to work.
    public val MAPS_CATALOG_URL: UrlSetting =
        register(
            UrlSetting(
                "maps.catalogUrl",
                "https://raw.githubusercontent.com/Aksor9/pawtrace/main/catalog/map-sources.json",
            ),
        )
    public val MAPS_MAX_STORAGE_MB: IntSetting = int("maps.maxStorageMb", 4096, 256..262_144)
    public val MAPS_FREE_SPACE_MARGIN_MB: IntSetting = int("maps.freeSpaceMarginMb", 500, 100..5000)
    public val MAPS_DOWNLOAD_CONCURRENCY: IntSetting = int("maps.downloadConcurrency", 4, 1..8)
    public val MAPS_DEFAULT_MAX_ZOOM: IntSetting = int("maps.defaultMaxZoom", 14, 8..16)
    public val MAPS_UPDATE_AFTER_DAYS: IntSetting = int("maps.updateAfterDays", 90, 1..3650)
    public val MAPS_OVERVIEW_ZOOM: IntSetting = int("maps.overviewZoom", 6, 3..8)
    public val MAPS_DEFAULT_RADIUS_KM: IntSetting = int("maps.defaultRadiusKm", 10, 1..100)
    public val MAPS_OWN_SOURCE_MAX_ZOOM: IntSetting = int("maps.ownSourceMaxZoom", 15, 8..18)
    public val MAPS_TYPICAL_TILE_BYTES: IntSetting = int("maps.typicalTileBytes", 25_000, 1_000..500_000)

    // Retention
    public val RETENTION_POSITIONS_OUTSIDE_OUTINGS_DAYS: IntSetting =
        int("retention.positionsOutsideOutingsDays", 30, 1..3650)
    public val RETENTION_TELEMETRY_DAYS: IntSetting = int("retention.telemetryDays", 30, 1..3650)
    public val RETENTION_COMMAND_LOG_DAYS: IntSetting = int("retention.commandLogDays", 30, 1..3650)
    public val RETENTION_ALERTS_DAYS: IntSetting = int("retention.alertsDays", 90, 1..3650)
    public val RETENTION_PACKET_LOG_MAX: IntSetting = int("retention.packetLogMax", 10_000, 1000..100_000)
    public val RETENTION_EVENT_LOG_MAX: IntSetting = int("retention.eventLogMax", 2000, 100..20_000)
    public val RETENTION_UNASSIGNED_NODES_HOURS: IntSetting = int("retention.unassignedNodesHours", 24, 1..720)

    // Templates: what the app writes in each kind of node
    public val TPL_TRACKER_FIELDS: FlagsSetting<NodeField> =
        allOf(
            "tpl.tracker.fields",
            NodeField.ROLE,
            NodeField.POSITION_BROADCAST,
            NodeField.GPS_UPDATE,
            NodeField.SMART_BROADCAST,
            NodeField.POSITION_FLAGS,
            NodeField.DEVICE_TELEMETRY,
            NodeField.EXTERNAL_NOTIFICATION_BELL,
        )
    public val TPL_TRACKER_ROLE: ChoiceSetting<NodeRole> = choice("tpl.tracker.role", NodeRole.TRACKER)
    public val TPL_TRACKER_POSITION_BROADCAST_SECS: IntSetting =
        int("tpl.tracker.positionBroadcastSecs", 60, 15..86_400)
    public val TPL_TRACKER_SMART_BROADCAST: ToggleSetting = toggle("tpl.tracker.smartBroadcast", false)
    public val TPL_TRACKER_DEVICE_TELEMETRY_SECS: IntSetting = int("tpl.tracker.deviceTelemetrySecs", 900, 60..86_400)
    public val TPL_TRACKER_EXTERNAL_NOTIFICATION_BELL: ToggleSetting =
        toggle("tpl.tracker.externalNotificationBell", true)
    public val TPL_TRACKER_POSITION_PRECISION_BITS: IntSetting = int("tpl.tracker.positionPrecisionBits", 32, 10..32)
    public val TPL_TRACKER_GPS_UPDATE_INTERVAL_SECS: IntSetting = int("tpl.tracker.gpsUpdateIntervalSecs", 30, 5..3600)
    public val TPL_TRACKER_POSITION_FLAGS: FlagsSetting<PositionFlag> =
        flags(
            "tpl.tracker.positionFlags",
            setOf(
                PositionFlag.ALTITUDE,
                PositionFlag.DOP,
                PositionFlag.SATINVIEW,
                PositionFlag.SPEED,
                PositionFlag.HEADING,
                PositionFlag.TIMESTAMP,
            ),
        )
    public val TPL_GATEWAY_FIELDS: FlagsSetting<NodeField> =
        allOf(
            "tpl.gateway.fields",
            NodeField.ROLE,
            NodeField.POSITION_BROADCAST,
            NodeField.GPS_UPDATE,
            NodeField.POSITION_FLAGS,
        )
    public val TPL_GATEWAY_ROLE: ChoiceSetting<NodeRole> = choice("tpl.gateway.role", NodeRole.CLIENT)

    /** Shorter than `alert.userPositionMaxAgeSec`: at rest, the last one can still replace that of the phone. */
    public val TPL_GATEWAY_POSITION_BROADCAST_SECS: IntSetting =
        int("tpl.gateway.positionBroadcastSecs", 90, 15..86_400)
    public val TPL_GATEWAY_GPS_UPDATE_INTERVAL_SECS: IntSetting = int("tpl.gateway.gpsUpdateIntervalSecs", 30, 5..3600)
    public val TPL_GATEWAY_POSITION_FLAGS: FlagsSetting<PositionFlag> =
        flags("tpl.gateway.positionFlags", setOf(PositionFlag.ALTITUDE, PositionFlag.DOP, PositionFlag.TIMESTAMP))
    public val TPL_REPEATER_FIELDS: FlagsSetting<NodeField> =
        allOf(
            "tpl.repeater.fields",
            NodeField.ROLE,
            NodeField.POSITION_BROADCAST,
            NodeField.GPS_UPDATE,
            NodeField.DEVICE_TELEMETRY,
        )
    public val TPL_REPEATER_ROLE: ChoiceSetting<NodeRole> = choice("tpl.repeater.role", NodeRole.ROUTER_LATE)
    public val TPL_REPEATER_POSITION_BROADCAST_SECS: IntSetting =
        int("tpl.repeater.positionBroadcastSecs", 43_200, 15..86_400)
    public val TPL_REPEATER_GPS_UPDATE_INTERVAL_SECS: IntSetting =
        int("tpl.repeater.gpsUpdateIntervalSecs", 43_200, 5..86_400)
    public val TPL_REPEATER_DEVICE_TELEMETRY_SECS: IntSetting =
        int("tpl.repeater.deviceTelemetrySecs", 43_200, 60..86_400)

    // Provisioning
    public val PRV_NODE_BLUETOOTH: ChoiceSetting<NodeBluetooth> = choice("prv.nodeBluetooth", NodeBluetooth.RANDOM_PIN)
    public val PRV_NETWORK_MODE: ChoiceSetting<NetworkMode> = choice("prv.networkMode", NetworkMode.SHARED)

    /** That of the public mesh around. */
    public val PRV_SHARED_PRESET: ChoiceSetting<RadioPreset> = choice("prv.sharedPreset", RadioPreset.LONG_FAST)

    /** Not that of the public mesh: in `EU_868` both have the same and only frequency (ADR-013). */
    public val PRV_ISOLATED_PRESET: ChoiceSetting<RadioPreset> = choice("prv.isolatedPreset", RadioPreset.MEDIUM_SLOW)

    /** How long the app waits for a node that has just been set up, after its restart and in the mesh. */
    public val PRV_CHECK_TIMEOUT_SEC: IntSetting = int("prv.checkTimeoutSec", 180, 30..900)

    // Activity
    public val STATS_MAX_SPEED_KMH: IntSetting = int("stats.maxSpeedKmh", 50, 5..120, OverrideLevel.SPECIES)
    public val STATS_MAX_UNCERTAINTY_M: IntSetting = int("stats.maxUncertaintyM", 50, 5..500)
    public val STATS_STATIONARY_JITTER_M: IntSetting = int("stats.stationaryJitterM", 10, 0..100)
    public val STATS_MOVING_SPEED_KMH: DecimalSetting = decimal("stats.movingSpeedKmh", 1.0, 0.1..10.0)
    public val STATS_GAP_FACTOR: DecimalSetting = decimal("stats.gapFactor", 3.0, 1.5..20.0)
    public val STATS_SPEED_SMOOTHING_FIXES: IntSetting = int("stats.speedSmoothingFixes", 3, 1..10)
    public val STATS_ELEVATION_HYSTERESIS_M: IntSetting = int("stats.elevationHysteresisM", 5, 0..50)
    public val STATS_USER_TRACK_INTERVAL_SEC: IntSetting = int("stats.userTrack.intervalSec", 10, 1..60)
    public val STATS_USER_TRACK_MIN_DISTANCE_M: IntSetting = int("stats.userTrack.minDistanceM", 10, 0..100)
    public val STATS_WEEK_STARTS_ON: ChoiceSetting<WeekStart> = choice("stats.weekStartsOn", WeekStart.MONDAY)
    public val STATS_ELEVATION_SOURCE: ChoiceSetting<ElevationSource> =
        choice("stats.elevationSource", ElevationSource.AUTOMATIC)

    /** The altitude is the median of these, because that of a GPS changes a lot. */
    public val STATS_ELEVATION_SMOOTHING_FIXES: IntSetting = int("stats.elevationSmoothingFixes", 5, 1..15)

    /** The metrics are good with both this one and the next one, and poor with any of the other two. */
    public val STATS_QUALITY_GOOD_COVERAGE_PCT: IntSetting = int("stats.quality.goodCoveragePct", 90, 1..100)
    public val STATS_QUALITY_GOOD_INTERVAL_SEC: IntSetting = int("stats.quality.goodIntervalSec", 30, 1..3600)
    public val STATS_QUALITY_POOR_COVERAGE_PCT: IntSetting = int("stats.quality.poorCoveragePct", 60, 0..99)
    public val STATS_QUALITY_POOR_INTERVAL_SEC: IntSetting = int("stats.quality.poorIntervalSec", 300, 2..86_400)

    private fun <S : Setting<*>> register(setting: S): S = setting.also(registered::add)

    private fun int(
        key: String,
        default: Int,
        range: IntRange,
        overrideLevel: OverrideLevel = OverrideLevel.NONE,
    ) = register(IntSetting(key, default, range, overrideLevel))

    private fun decimal(
        key: String,
        default: Double,
        range: ClosedFloatingPointRange<Double>,
    ) = register(DecimalSetting(key, default, range))

    private fun toggle(
        key: String,
        default: Boolean,
        overrideLevel: OverrideLevel = OverrideLevel.NONE,
    ) = register(ToggleSetting(key, default, overrideLevel))

    private inline fun <reified E : Enum<E>> choice(
        key: String,
        default: E,
    ) = register(ChoiceSetting(key, default, enumValues<E>().toList()))

    private inline fun <reified E : Enum<E>> flags(
        key: String,
        default: Set<E>,
    ) = register(FlagsSetting(key, default, enumValues<E>().toList()))

    /** Only these options, and all of them until the user takes some away. */
    private fun <E : Enum<E>> allOf(
        key: String,
        vararg options: E,
    ) = register(FlagsSetting(key, options.toSet(), options.toList()))
}
