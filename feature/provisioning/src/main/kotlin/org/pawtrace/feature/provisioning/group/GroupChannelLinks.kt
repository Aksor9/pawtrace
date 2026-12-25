package org.pawtrace.feature.provisioning.group

/** Where the user can go from the private channel. */
class GroupChannelLinks(
    val onBack: () -> Unit,
    /** To write it in a node. */
    val onOpenSetup: () -> Unit,
)
