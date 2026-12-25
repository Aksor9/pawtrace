package org.pawtrace.feature.outings.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.OutingModeSwitch
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.freshnessText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.outing.AnimalCheck
import org.pawtrace.core.domain.outing.CheckLight
import org.pawtrace.core.domain.outing.GpsCheck
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.feature.outings.R
import org.pawtrace.core.designsystem.R as DesignR

/** Each light has its own shape, because the colour is not enough. */
@Composable
internal fun Light(light: CheckLight) {
    val status = PawTraceTheme.status
    val (icon, text, color) =
        when (light) {
            CheckLight.GREEN -> Look(DesignR.drawable.ic_check_circle, R.string.light_green, status.live)
            CheckLight.YELLOW -> Look(DesignR.drawable.ic_warning, R.string.light_yellow, status.delayed)
            CheckLight.RED -> Look(DesignR.drawable.ic_close_circle, R.string.light_red, status.lost)
        }
    Icon(painterResource(icon), stringResource(text), tint = color)
}

private data class Look(
    val icon: Int,
    val text: Int,
    val color: Color,
)

/** What the user can do about a check that is not green. */
internal class CheckAction(
    val text: String,
    val onClick: () -> Unit,
)

/** One thing that the outing needs. */
@Composable
internal fun CheckItem(
    light: CheckLight,
    title: String,
    text: String,
    action: CheckAction,
) = Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium, vertical = Spacing.Small)) {
    LightRow(light) {
        Text(title)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    if (light != CheckLight.GREEN) {
        OutlinedButton(
            action.onClick,
            Modifier.padding(start = LIGHT_WIDTH, top = Spacing.Small).heightIn(min = TouchTarget.Critical),
        ) { Text(action.text, color = MaterialTheme.colorScheme.primary) }
    }
}

/** An animal, and how its collar is if it goes. */
@Composable
internal fun AnimalItem(
    check: AnimalCheck,
    goes: Boolean,
    onChange: (Boolean) -> Unit,
    onOutingMode: (Boolean) -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    val subject = check.status.subject
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(goes, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = TouchTarget.Critical)
            .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
        Arrangement.spacedBy(Spacing.Medium),
        Alignment.CenterVertically,
    ) {
        Checkbox(goes, onCheckedChange = null)
        val icon = SubjectIcons.painter(subject.iconKey)
        SubjectAvatar(subject.name, Color(subject.color.value), icon = icon, photoUri = subject.photoUri)
        Text(subject.name, style = MaterialTheme.typography.titleMedium)
    }
    if (goes) {
        Column(
            Modifier.padding(start = LIGHT_WIDTH, end = Spacing.Medium, bottom = Spacing.Small),
            Arrangement.spacedBy(Spacing.Small),
        ) {
            LightRow(check.gps.light) { Text(check.gpsText()) }
            // Without a collar there is no battery to speak of.
            if (check.gps != GpsCheck.NO_TRACKER) LightRow(check.batteryLight) { Text(check.batteryText()) }
            if (check.missingDetails.isNotEmpty()) LightRow(CheckLight.YELLOW) { Text(check.missingText()) }
        }
        // It has no light, but its text is under the others.
        check.outingMode?.let { mode ->
            Box(Modifier.padding(start = LIGHT_WIDTH + Spacing.Large)) { OutingModeSwitch(mode, onOutingMode) }
        }
    }
}

/** A screen reader says it all at once. */
@Composable
private fun LightRow(
    light: CheckLight,
    content: @Composable () -> Unit,
) = Row(
    Modifier.semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(Spacing.Medium),
) {
    Light(light)
    Column { content() }
}

/** What is wrong with the GPS of the collar and what to do, with the age of its last good position. */
@Composable
private fun AnimalCheck.gpsText(): String {
    val age =
        status.tracker
            ?.validFix
            ?.age
            ?.let { ageText(it) }
    val freshness = status.tracker?.freshness?.let { freshnessText(it) }
    return when (gps) {
        GpsCheck.READY, GpsCheck.DELAYED -> {
            stringResource(R.string.check_position, freshness.orEmpty(), age.orEmpty())
        }

        GpsCheck.NO_FIX -> {
            if (age == null) {
                stringResource(R.string.check_no_fix_yet)
            } else {
                stringResource(R.string.check_no_fix, age)
            }
        }

        GpsCheck.SILENT -> {
            if (age == null) {
                stringResource(R.string.check_position_none)
            } else {
                stringResource(R.string.check_position_old, freshness.orEmpty(), age)
            }
        }

        GpsCheck.SUSPECT -> {
            stringResource(DesignR.string.tracker_suspect)
        }

        GpsCheck.NO_TRACKER -> {
            stringResource(R.string.check_no_tracker)
        }
    }
}

@Composable
private fun AnimalCheck.batteryText(): String {
    val battery = status.battery ?: return stringResource(R.string.check_battery_unknown)
    val text = if (battery.isLow) R.string.check_battery_low else DesignR.string.battery_description
    return stringResource(text, battery.percent)
}

@Composable
private fun AnimalCheck.missingText(): String {
    val names = missingDetails.sorted().mapNotNull { it.title }.map { stringResource(it) }
    return stringResource(R.string.check_missing_details, names.joinToString())
}

/** `null` for those that the app does not need. */
private val PositionFlag.title: Int?
    get() =
        when (this) {
            PositionFlag.ALTITUDE -> R.string.detail_altitude
            PositionFlag.DOP -> R.string.detail_accuracy
            PositionFlag.SATINVIEW -> R.string.detail_satellites
            else -> null
        }

/** Under the text of the row above, and not under its icon. */
private val LIGHT_WIDTH = Spacing.Large + Spacing.Medium
