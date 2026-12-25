package org.pawtrace.feature.settings

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.legal.ThirdPartyWork
import org.pawtrace.feature.settings.about.AboutScreen
import org.pawtrace.feature.settings.about.AboutUiState
import org.pawtrace.feature.settings.about.TextScreen
import org.pawtrace.feature.settings.about.TextUiState
import org.pawtrace.feature.settings.about.WorksScreen
import org.pawtrace.feature.settings.about.WorksUiState
import org.pawtrace.feature.settings.privacy.DeletionProgress
import org.pawtrace.feature.settings.privacy.PrivacyScreen
import org.pawtrace.feature.settings.privacy.PrivacyUiState

class AboutScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    // Privacy

    private fun capturePrivacy(
        name: String,
        state: PrivacyUiState,
    ) = capture(name) { PrivacyScreen(state, {}, PrivacyLinks({}, {}, {}), Modifier.height(1_600.dp)) }

    @Test
    fun privacy() = capturePrivacy("privacy", PrivacyUiState())

    @Test
    fun privacyWithProblems() {
        val failure = DeletionProgress.Failed(AppError.Storage("erase"))
        capturePrivacy("privacy-problems", PrivacyUiState(fastCollars = 2, failure))
    }

    // About

    private fun captureAbout(
        name: String,
        mapAuthors: List<String>,
    ) = capture(name) {
        val state = AboutUiState("0.0.1 (1, release)", "GPL", mapAuthors)
        AboutScreen(state, AboutLinks({}, { _, _ -> }, {}, {}), Modifier.height(1_600.dp))
    }

    @Test
    fun about() = captureAbout("about", listOf("© Mapterhorn", "© OpenStreetMap contributors, Protomaps"))

    @Test
    fun aboutWithoutMaps() = captureAbout("about-no-maps", emptyList())

    // The licenses

    private fun captureWorks(
        name: String,
        state: WorksUiState,
    ) = capture(name) { WorksScreen(state, {}, { _, _ -> }, {}, Modifier.height(600.dp)) }

    @Test
    fun worksLoading() = captureWorks("works-loading", WorksUiState.Loading)

    @Test
    fun worksFailed() = captureWorks("works-error", WorksUiState.Failed(AppError.Storage("licenses")))

    @Test
    fun works() {
        val works =
            listOf(
                ThirdPartyWork("Camera Core", "1.7.0", listOf("Apache-2.0", "BSD-3-Clause"), "camera"),
                ThirdPartyWork("MapLibre Android (OpenGL ES)", "13.8.1", listOf("BSD-2-Clause"), "maplibre"),
                ThirdPartyWork("Meshtastic Protobufs", "2.8.4", listOf("GPL-3.0"), "GPL"),
                ThirdPartyWork("Noto Sans", version = null, listOf("OFL-1.1"), "OFL"),
            )
        captureWorks("works", WorksUiState.Content(works))
    }

    private fun captureText(
        name: String,
        state: TextUiState,
    ) = capture(name) { TextScreen("Noto Sans", state, {}, {}, Modifier.height(600.dp)) }

    @Test
    fun textLoading() = captureText("text-loading", TextUiState.Loading)

    @Test
    fun textFailed() = captureText("text-error", TextUiState.Failed(AppError.Storage("licenses")))

    @Test
    fun text() {
        val paragraphs =
            listOf(
                "Copyright 2022 The Noto Project Authors",
                "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
                "PREAMBLE\nThe goals of the Open Font License (OFL) are to stimulate worldwide development of fonts.",
            )
        captureText("text", TextUiState.Content(paragraphs))
    }
}
