package org.pawtrace.app.alerts

import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest

class CriticalAlertScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    @Test
    fun alert() =
        capture("critical-alert") {
            CriticalAlertScreen(
                title = "Luna is far away",
                text = "1.2 km from you. The limit is 300 m.",
                onAcknowledge = {},
                onOpen = {},
            )
        }
}
