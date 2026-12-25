package org.pawtrace.feature.settings.entry

import androidx.annotation.StringRes
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Setting

/** How the user sees a setting. */
internal data class SettingEntry(
    val setting: Setting<*>,
    @param:StringRes val title: Int,
    /** Of the numbers. */
    val measure: Measure = Measure.NUMBER,
    /** The others are only for those who ask for all of them (REV-17). */
    val isBasic: Boolean = false,
    @param:StringRes val help: Int? = null,
    /** What it is about, if a section has several things with the same settings. */
    @param:StringRes val group: Int? = null,
)
