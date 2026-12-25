package org.pawtrace.feature.settings

import org.pawtrace.feature.settings.entry.SettingsSection

/** Where the settings lead to. */
class SettingsLinks(
    val onBack: () -> Unit,
    val onOpenUsage: () -> Unit,
    val onOpenSection: (SettingsSection) -> Unit,
    val onOpenProtocol: () -> Unit,
    val onOpenPrivacy: () -> Unit,
    val onOpenAbout: () -> Unit,
)

/** Where the privacy screen leads to. */
class PrivacyLinks(
    val onBack: () -> Unit,
    val onChooseTime: () -> Unit,
    val onSaveBackup: () -> Unit,
)

/** Where the screen about the app leads to. */
class AboutLinks(
    val onBack: () -> Unit,
    /** The title and the name of a text of the licenses. */
    val onOpenText: (title: String, text: String) -> Unit,
    val onOpenWorks: () -> Unit,
    val onOpenPrivacy: () -> Unit,
)
