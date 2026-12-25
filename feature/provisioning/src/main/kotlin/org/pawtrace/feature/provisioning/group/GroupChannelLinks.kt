package org.pawtrace.feature.provisioning.group

/** Where the user can go from the private channel. */
class GroupChannelLinks(
    val onBack: () -> Unit,
    /** To write it in a node. */
    val onOpenSetup: () -> Unit,
    /** To give the group to another person. */
    val onShare: () -> Unit,
    /** To have the group of another person. */
    val onJoin: () -> Unit,
)
