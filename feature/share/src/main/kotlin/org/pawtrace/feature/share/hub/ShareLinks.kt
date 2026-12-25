package org.pawtrace.feature.share.hub

/** What the app can give to another phone or to another program, and take from it. */
class ShareLinks(
    val onShareGroup: () -> Unit,
    val onJoinGroup: () -> Unit,
    val onExport: () -> Unit,
    val onBackUp: () -> Unit,
    val onRestore: () -> Unit,
    val onBack: () -> Unit,
)
