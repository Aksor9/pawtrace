package org.pawtrace.feature.share.restore

/** What the user can do in the screen that reads a backup. */
internal class RestoreActions(
    val onEvent: (RestoreUiEvent) -> Unit = {},
    val onOpenFile: () -> Unit = {},
    val onBack: () -> Unit = {},
)
