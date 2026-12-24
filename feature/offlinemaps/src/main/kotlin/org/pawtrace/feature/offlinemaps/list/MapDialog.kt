package org.pawtrace.feature.offlinemaps.list

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.feature.offlinemaps.ChoiceDialog
import org.pawtrace.feature.offlinemaps.R

/** What is open above the list. */
internal sealed interface MapDialog {
    val region: OfflineRegion

    data class Rename(
        override val region: OfflineRegion,
    ) : MapDialog

    data class Delete(
        override val region: OfflineRegion,
    ) : MapDialog

    /** A download that would leave nothing. */
    data class Cancel(
        override val region: OfflineRegion,
    ) : MapDialog
}

@Composable
internal fun MapDialog(
    dialog: MapDialog,
    onEvent: (OfflineMapsUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    val region = dialog.region
    val delete = { onEvent(OfflineMapsUiEvent.DeleteConfirmed(region.id)) }
    when (dialog) {
        is MapDialog.Rename -> {
            RenameDialog(region, onEvent, onClose)
        }

        is MapDialog.Delete -> {
            ChoiceDialog(
                stringResource(R.string.maps_delete_title, region.name),
                R.string.maps_delete,
                delete,
                onClose,
            ) {
                Text(stringResource(R.string.maps_delete_text))
            }
        }

        is MapDialog.Cancel -> {
            val title = stringResource(R.string.maps_cancel_title, region.name)
            ChoiceDialog(title, R.string.maps_cancel_confirm, delete, onClose, dismiss = R.string.maps_cancel_dismiss) {
                Text(stringResource(R.string.maps_cancel_text))
            }
        }
    }
}

@Composable
private fun RenameDialog(
    region: OfflineRegion,
    onEvent: (OfflineMapsUiEvent) -> Unit,
    onClose: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(region.name) }
    ChoiceDialog(
        title = stringResource(R.string.maps_rename_title),
        confirm = R.string.maps_save,
        onConfirm = { onEvent(OfflineMapsUiEvent.Renamed(region.id, name)) },
        onClose = onClose,
        isReady = name.isNotBlank(),
    ) {
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.maps_name)) }, singleLine = true)
    }
}
