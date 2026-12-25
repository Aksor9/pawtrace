package org.pawtrace.feature.share.join

/** What the user can do in the screen that takes the group of another person. */
internal class JoinGroupActions(
    val onEvent: (JoinGroupUiEvent) -> Unit = {},
    /** Asks for the camera first. */
    val onScan: () -> Unit = {},
    val onOpenFile: () -> Unit = {},
    val links: JoinGroupLinks = JoinGroupLinks({}, {}),
)
