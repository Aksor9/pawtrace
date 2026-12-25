package org.pawtrace.feature.settings

import org.pawtrace.feature.settings.entry.SettingsSection

/** Where the settings lead to. */
class SettingsLinks(
    val onBack: () -> Unit,
    val onOpenSection: (SettingsSection) -> Unit,
    val onOpenProtocol: () -> Unit,
)
