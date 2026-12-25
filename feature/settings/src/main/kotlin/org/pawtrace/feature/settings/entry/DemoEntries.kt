package org.pawtrace.feature.settings.entry

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val DemoEntries =
    listOf(
        SettingEntry(
            Defaults.DEMO_ANIMAL_SOURCE,
            R.string.set_demo_animal_source,
            isBasic = true,
            help = R.string.set_demo_animal_source_help,
        ),
        SettingEntry(Defaults.DEMO_SCENARIO, R.string.set_demo_scenario, isBasic = true),
    )
