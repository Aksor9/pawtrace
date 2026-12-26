package org.pawtrace.app.alerts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest

class CriticalAlertScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    @Test
    fun alert() =
        capture("critical-alert") {
            Box(Modifier.height(640.dp)) {
                CriticalAlertScreen(
                    title = "Luna is far away",
                    text = "1.2 km from you. The limit is 300 m.",
                    onAcknowledge = {},
                    onOpen = {},
                )
            }
        }
}
