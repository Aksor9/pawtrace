package org.pawtrace.feature.settings.entry

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.format.languageName
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.AutoSearch
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.CoordinateFormat
import org.pawtrace.core.domain.settings.ElevationSource
import org.pawtrace.core.domain.settings.GatewayGpsUse
import org.pawtrace.core.domain.settings.Hand
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.settings.NodeBluetooth
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.settings.WeekStart
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.feature.settings.R

/** An option for people. */
@Composable
internal fun optionText(option: Enum<*>): String =
    when (option) {
        is RadioPreset -> option.title
        else -> titleOf(option)?.let { stringResource(it) } ?: option.name
    }

/** An empty [tag] is the language of the phone. */
@Composable
internal fun languageText(tag: String): String =
    if (tag.isEmpty()) stringResource(R.string.option_language_system) else languageName(tag)

/** Those that the user can choose. */
internal val ChoiceSetting<*>.offered: List<Enum<*>> get() = options.filter { it != AnimalSource.UNDECIDED }

@StringRes
internal fun titleOf(option: Enum<*>): Int? =
    when (option) {
        is NodeField -> option.title
        is NodeRole -> option.title
        is PositionFlag -> option.title
        else -> Titles[option]
    }

private val Titles: Map<Enum<*>, Int> =
    mapOf(
        Units.METRIC to R.string.option_units_metric,
        Units.IMPERIAL to R.string.option_units_imperial,
        CoordinateFormat.DECIMAL to R.string.option_coordinates_decimal,
        CoordinateFormat.DMS to R.string.option_coordinates_dms,
        CoordinateFormat.UTM to R.string.option_coordinates_utm,
        ThemeMode.SYSTEM to R.string.option_theme_system,
        ThemeMode.LIGHT to R.string.option_theme_light,
        ThemeMode.DARK to R.string.option_theme_dark,
        ThemeMode.HIGH_CONTRAST to R.string.option_theme_contrast,
        ThemeMode.NIGHT to R.string.option_theme_night,
        Hand.RIGHT to R.string.option_hand_right,
        Hand.LEFT to R.string.option_hand_left,
        AutoSearch.NEVER to R.string.option_auto_never,
        AutoSearch.ASK to R.string.option_auto_ask,
        AutoSearch.ALWAYS to R.string.option_auto_always,
        GatewayGpsUse.NEVER to R.string.option_gps_never,
        GatewayGpsUse.AUTOMATIC to R.string.option_gps_automatic,
        GatewayGpsUse.ALWAYS to R.string.option_gps_always,
        ElevationSource.GPS to R.string.option_elevation_gps,
        ElevationSource.ELEVATION_MODEL to R.string.option_elevation_model,
        ElevationSource.AUTOMATIC to R.string.option_elevation_automatic,
        WeekStart.MONDAY to R.string.option_week_monday,
        WeekStart.SUNDAY to R.string.option_week_sunday,
        NodeBluetooth.RANDOM_PIN to R.string.option_node_pin,
        NodeBluetooth.DISABLED to R.string.option_node_no_bluetooth,
        NetworkMode.SHARED to R.string.option_network_shared,
        NetworkMode.ISOLATED to R.string.option_network_isolated,
        AnimalSource.COLLARS to R.string.option_source_collars,
        AnimalSource.SIMULATOR to R.string.option_source_simulator,
    )

/** What the demo can play, by its identifier. */
val DemoScenarios: Map<String, Int> =
    mapOf(
        "demo" to R.string.scenario_demo,
        "walk" to R.string.scenario_walk,
        "lost-dog" to R.string.scenario_lost,
        "battery-drain" to R.string.scenario_battery,
        "collar-dropped" to R.string.scenario_dropped,
        "gateway-flaps" to R.string.scenario_flaps,
        "herd-100" to R.string.scenario_herd,
        "factory-collar" to R.string.scenario_factory,
        "bad-time" to R.string.scenario_time,
        "duplicates" to R.string.scenario_repeated,
    )
