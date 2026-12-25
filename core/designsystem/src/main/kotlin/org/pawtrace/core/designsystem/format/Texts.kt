package org.pawtrace.core.designsystem.format

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.freshness.Freshness
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The age of a position, for example "2 min ago". */
@Composable
fun ageText(age: Duration): String {
    val days = age.inWholeDays.toInt()
    val hours = age.inWholeHours.toInt()
    return when {
        days > 0 -> pluralStringResource(R.plurals.age_days, days, days)
        hours > 0 -> stringResource(R.string.age_hours, hours, (age.inWholeMinutes % MINUTES_PER_HOUR).toInt())
        age.inWholeMinutes > 0 -> stringResource(R.string.age_minutes, age.inWholeMinutes.toInt())
        else -> stringResource(R.string.age_seconds, age.inWholeSeconds.toInt().coerceAtLeast(0))
    }
}

/** The size of a file, for example "45 MB". */
@Composable
fun sizeText(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** How long something lasts, for example "1 h 20 min". */
@Composable
fun durationText(duration: Duration): String {
    val hours = duration.inWholeHours.toInt()
    val minutes = (duration.inWholeMinutes % MINUTES_PER_HOUR).toInt()
    return if (hours > 0) {
        stringResource(R.string.duration_hours, hours, minutes)
    } else {
        stringResource(R.string.duration_minutes, minutes)
    }
}

/** How often something happens, for example "45 s", "15 min" or "12 h". */
@Composable
fun intervalText(interval: Duration): String =
    when {
        interval < SHORT_INTERVAL -> {
            stringResource(R.string.duration_seconds, interval.inWholeSeconds.toInt())
        }

        interval == interval.inWholeHours.hours -> {
            stringResource(R.string.duration_whole_hours, interval.inWholeHours.toInt())
        }

        else -> {
            durationText(interval)
        }
    }

/** A direction from the true north, for example "to the northeast". It needs no compass. */
@Composable
fun compassText(bearingDeg: Double): String = stringResource(CompassPoints[compassPoint(bearingDeg)])

internal fun compassPoint(bearingDeg: Double): Int =
    (bearingDeg * CompassPoints.size / FULL_TURN).roundToInt().mod(CompassPoints.size)

private val CompassPoints =
    listOf(
        R.string.compass_n,
        R.string.compass_ne,
        R.string.compass_e,
        R.string.compass_se,
        R.string.compass_s,
        R.string.compass_sw,
        R.string.compass_w,
        R.string.compass_nw,
    )

/** A direction for those who can not see an arrow: straight ahead is twelve o'clock. */
@Composable
fun clockDirectionText(bearingDeg: Float): String {
    val hour = clockHour(bearingDeg)
    return pluralStringResource(R.plurals.clock_direction, hour, hour)
}

internal fun clockHour(bearingDeg: Float): Int {
    val hour = (bearingDeg / DEGREES_PER_HOUR).roundToInt().mod(HOURS)
    return if (hour == 0) HOURS else hour
}

@Composable
fun freshnessText(freshness: Freshness): String =
    stringResource(
        when (freshness) {
            Freshness.NO_DATA -> R.string.freshness_no_data
            Freshness.LIVE -> R.string.freshness_live
            Freshness.DELAYED -> R.string.freshness_delayed
            Freshness.STALE -> R.string.freshness_stale
            Freshness.LOST -> R.string.freshness_lost
        },
    )

/** Message for the user. It never shows the details of the error, which are for the logs. */
@get:StringRes
val AppError.message: Int
    get() =
        when (this) {
            AppError.NotConnected -> R.string.error_con_001
            AppError.GatewayUnreachable -> R.string.error_con_002
            AppError.BluetoothOff -> R.string.error_con_003
            AppError.BluetoothNotAllowed -> R.string.error_con_004
            AppError.WrongPin -> R.string.error_con_005
            AppError.PairingOutdated -> R.string.error_con_006
            AppError.NotAGateway -> R.string.error_con_007
            AppError.FirmwareTooOld -> R.string.error_con_008
            AppError.RegionNotSet -> R.string.error_con_009
            AppError.LocalNetworkNotAllowed -> R.string.error_con_010
            is AppError.SearchFailed -> R.string.error_con_011
            AppError.LocationNotAllowed -> R.string.error_con_012
            AppError.LocationOff -> R.string.error_con_013
            AppError.NoChannel -> R.string.error_con_014
            AppError.NotAuthorized -> R.string.error_cmd_001
            is AppError.Refused -> R.string.error_cmd_002
            AppError.NoPosition -> R.string.error_cmd_003
            AppError.CollarResting -> R.string.error_cmd_004
            AppError.PublicChannel -> R.string.error_cmd_005
            AppError.AdministratorsFull -> R.string.error_cmd_006
            is AppError.Timeout -> R.string.error_gen_001
            is AppError.InvalidInput -> R.string.error_gen_002
            is AppError.NotFound -> R.string.error_gen_003
            is AppError.InUse -> R.string.error_gen_004
            AppError.PictureUnreadable -> R.string.error_ani_001
            AppError.OutingInProgress -> R.string.error_sal_001
            AppError.MapFileDamaged -> R.string.error_map_001
            AppError.MapFileUnsupported -> R.string.error_map_002
            AppError.MapRangesNotAllowed -> R.string.error_map_003
            AppError.MapDownloadInterrupted -> R.string.error_map_004
            AppError.MapNotAvailable -> R.string.error_map_005
            AppError.MapAreaEmpty -> R.string.error_map_006
            AppError.MapAreaTooBig -> R.string.error_map_007
            AppError.MapAccessDenied -> R.string.error_map_008
            AppError.MapCatalogueInvalid -> R.string.error_map_009
            AppError.MapNoSpace -> R.string.error_map_010
            AppError.MapStorageFull -> R.string.error_map_011
            AppError.NotificationsBlocked -> R.string.error_not_001
            is AppError.Storage -> R.string.error_sto_001
            AppError.FileTooBig -> R.string.error_sto_002
            AppError.ZoneFileUnreadable -> R.string.error_zon_001
            AppError.DocumentUnreadable -> R.string.error_exp_001
            AppError.DocumentTooNew -> R.string.error_exp_002
            AppError.PasswordNeeded -> R.string.error_exp_003
            AppError.WrongPassword -> R.string.error_exp_004
            AppError.ChannelLinkUnsupported -> R.string.error_exp_005
            AppError.CameraNotAllowed -> R.string.error_exp_006
            AppError.CameraUnavailable -> R.string.error_exp_007
            is AppError.Unexpected -> R.string.error_gen_999
        }

@get:StringRes
val SuggestedAction.label: Int
    get() =
        when (this) {
            SuggestedAction.RETRY -> R.string.action_retry
            SuggestedAction.CONNECT_GATEWAY -> R.string.action_connect_gateway
            SuggestedAction.TURN_ON_BLUETOOTH -> R.string.action_turn_on_bluetooth
            SuggestedAction.ALLOW_BLUETOOTH -> R.string.action_allow_bluetooth
            SuggestedAction.OPEN_BLUETOOTH_SETTINGS -> R.string.action_open_bluetooth_settings
            SuggestedAction.ALLOW_LOCAL_NETWORK -> R.string.action_allow_local_network
            SuggestedAction.ALLOW_LOCATION -> R.string.action_allow_location
            SuggestedAction.TURN_ON_LOCATION -> R.string.action_turn_on_location
            SuggestedAction.FIX_INPUT -> R.string.action_fix_input
            SuggestedAction.OPEN_OUTING -> R.string.action_open_outing
            SuggestedAction.ALLOW_NOTIFICATIONS -> R.string.action_allow_notifications
            SuggestedAction.ALLOW_CAMERA -> R.string.action_allow_camera
            SuggestedAction.DISMISS -> R.string.action_dismiss
            SuggestedAction.REPORT -> R.string.action_report
        }

/** From here on the seconds say nothing. */
private val SHORT_INTERVAL = 2.minutes
private const val MINUTES_PER_HOUR = 60
private const val HOURS = 12
private const val DEGREES_PER_HOUR = 30f
private const val FULL_TURN = 360
