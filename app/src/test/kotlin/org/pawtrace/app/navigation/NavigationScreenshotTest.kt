package org.pawtrace.app.navigation

import androidx.compose.foundation.layout.Column
import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest

class NavigationScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    @Test
    fun more() =
        capture("more") {
            Column {
                MoreScreen({})
                TabBar({ it == Tab.MORE }) {}
            }
        }
}
