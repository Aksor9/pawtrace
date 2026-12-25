package org.pawtrace.core.designsystem.phone

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable

// The app sees only the files that the user chooses, so it needs no permission.

/** Opens one that already exists. */
@Composable
fun rememberFilePicker(onPicked: (address: String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) onPicked(it.toString()) }
    return {
        try {
            // Few phones know what a GeoJSON file is, and the apps with which people send files often forget
            // what kind they are, so it can not leave out the rest.
            launcher.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            // This phone has nothing to choose files with. It is told as a file that is not there.
            onPicked("")
        }
    }
}

/** Creates a new one where the user wants. */
@Composable
fun rememberFileChooser(
    mimeType: String,
    onChosen: (address: String) -> Unit,
): (name: String) -> Unit {
    val launcher =
        rememberLauncherForActivityResult(CreateDocument(mimeType)) { if (it != null) onChosen(it.toString()) }
    return { name ->
        try {
            launcher.launch(name)
        } catch (_: ActivityNotFoundException) {
            // As a file that can not be written.
            onChosen("")
        }
    }
}
