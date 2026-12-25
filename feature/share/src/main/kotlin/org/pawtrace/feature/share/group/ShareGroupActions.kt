package org.pawtrace.feature.share.group

/** What the user can do in the screen that shares the group. */
internal class ShareGroupActions(
    val onEvent: (ShareGroupUiEvent) -> Unit = {},
    /** Both ask first who holds the phone. */
    val onShowCode: () -> Unit = {},
    val onSaveFile: () -> Unit = {},
    val onOpenGroup: () -> Unit = {},
    val onBack: () -> Unit = {},
)
