package org.pawtrace.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.res.stringResource
import org.junit.Test
import org.pawtrace.app.R
import org.pawtrace.core.designsystem.testing.ScreenshotTest

class NavigationScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    @Test
    fun more() =
        capture("more") {
            Column {
                MoreScreen(MoreEntry.entries) {}
                TabBar(Tab.entries, { it == Tab.MORE }) {}
            }
        }

    @Test
    fun comingSoon() = capture("coming-soon") { ComingSoon(stringResource(R.string.more_gateways)) {} }
}
