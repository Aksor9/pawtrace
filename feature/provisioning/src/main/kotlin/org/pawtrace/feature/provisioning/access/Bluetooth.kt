package org.pawtrace.feature.provisioning.access

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.PinDialog
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.provisioning.CollarAccess
import org.pawtrace.feature.provisioning.R
import org.pawtrace.core.designsystem.R as DesignR

/** The other way to change a collar, for whoever is near (RF-PRV-08). */
@Composable
internal fun Bluetooth(
    state: CollarAccessUiState.Ready,
    onEvent: (CollarAccessUiEvent) -> Unit,
    onShowPin: () -> Unit,
) {
    val access = state.access
    HorizontalDivider()
    Text(
        stringResource(R.string.access_bluetooth),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
    Text(stringResource(access.bluetooth?.title ?: R.string.access_bluetooth_unknown))
    if (access.bluetooth?.isOpen == true) Notice(stringResource(R.string.access_bluetooth_open))
    access.bluetoothSaidAt?.let {
        Text(
            stringResource(R.string.access_said, LocalContext.current.momentText(it, state.now)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (access.canChange) Changes(access, onEvent)
    Wide(R.string.access_bluetooth_ask, enabled = !access.isBusy) { onEvent(CollarAccessUiEvent.AskBluetoothClicked) }
    if (access.bluetooth == BluetoothState.OWN_PIN) Wide(DesignR.string.pin_show, onClick = onShowPin)
    state.pin?.let { answer -> PinDialog(access.collar, answer) { onEvent(CollarAccessUiEvent.PinHidden) } }
}

@Composable
private fun Changes(
    access: CollarAccess,
    onEvent: (CollarAccessUiEvent) -> Unit,
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val bluetooth = access.bluetooth ?: return
    val turnOn = { onEvent(CollarAccessUiEvent.BluetoothChosen(isOn = true)) }
    if (bluetooth == BluetoothState.OFF) {
        Wide(R.string.access_bluetooth_on, enabled = !access.isBusy, turnOn)
    } else {
        if (bluetooth.isOpen) Wide(R.string.access_bluetooth_secure, enabled = !access.isBusy, turnOn)
        Wide(R.string.access_bluetooth_off, enabled = !access.isBusy) { isAsking = true }
    }
    if (isAsking) {
        QuestionDialog(
            R.string.access_bluetooth_off_text,
            yes = R.string.access_bluetooth_off_yes,
            no = R.string.access_cancel,
            onClose = { isAsking = false },
        ) { onEvent(CollarAccessUiEvent.BluetoothChosen(isOn = false)) }
    }
}

@Composable
private fun Wide(
    @StringRes text: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = OutlinedButton(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical),
    enabled = enabled,
) { Text(stringResource(text), style = MaterialTheme.typography.titleMedium) }
