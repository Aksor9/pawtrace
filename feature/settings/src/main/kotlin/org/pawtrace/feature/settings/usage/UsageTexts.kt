package org.pawtrace.feature.settings.usage

import androidx.annotation.StringRes
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.feature.settings.R

@get:StringRes
internal val UsageProfile.label: Int
    get() =
        when (this) {
            UsageProfile.HIKING -> R.string.usage_hiking
            UsageProfile.LIVESTOCK -> R.string.usage_livestock
            UsageProfile.RESCUE -> R.string.usage_rescue
            UsageProfile.HUNTING -> R.string.usage_hunting
            UsageProfile.CUSTOM -> R.string.usage_custom
        }

/** Whom it is for. */
@get:StringRes
internal val UsageProfile.help: Int?
    get() =
        when (this) {
            UsageProfile.HIKING -> R.string.usage_hiking_help
            UsageProfile.LIVESTOCK -> R.string.usage_livestock_help
            UsageProfile.RESCUE -> R.string.usage_rescue_help
            UsageProfile.HUNTING -> R.string.usage_hunting_help
            UsageProfile.CUSTOM -> null
        }
