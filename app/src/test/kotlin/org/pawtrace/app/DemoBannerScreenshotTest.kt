package org.pawtrace.app

import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest

class DemoBannerScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    @Test
    fun banner() = capture("demo-banner") { DemoBanner {} }
}
