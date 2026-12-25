package org.pawtrace.feature.diagnostics

/** Where the diagnostics lead. */
class DiagnosticsLinks(
    val onBack: () -> Unit,
    val onOpenReport: () -> Unit,
    val onOpenPackets: () -> Unit,
)
