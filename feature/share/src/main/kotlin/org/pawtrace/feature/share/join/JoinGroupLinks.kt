package org.pawtrace.feature.share.join

/** Where the user can go from the group of somebody else. */
class JoinGroupLinks(
    val onBack: () -> Unit,
    /** To write the channel in their node. */
    val onOpenSetup: () -> Unit,
)
