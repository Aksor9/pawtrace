package org.pawtrace.feature.settings

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.home.SettingsScreen
import org.pawtrace.feature.settings.home.SettingsUiState
import org.pawtrace.feature.settings.protocol.ProtocolFiles
import org.pawtrace.feature.settings.protocol.ProtocolProgress
import org.pawtrace.feature.settings.protocol.ProtocolScreen
import org.pawtrace.feature.settings.protocol.ProtocolUiEvent
import org.pawtrace.feature.settings.protocol.ProtocolUiState
import org.pawtrace.feature.settings.section.SectionScreen
import org.pawtrace.feature.settings.section.SectionUiEvent
import org.pawtrace.feature.settings.section.SectionUiState
import org.pawtrace.feature.settings.section.SettingProblem
import org.pawtrace.feature.settings.section.rowOf

class SettingsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    // The menu

    private val basic = SettingsSection.entries.filter { it.entries(isAdvanced = false).isNotEmpty() }

    private fun captureMenu(
        name: String,
        state: SettingsUiState,
    ) = capture(name) {
        SettingsScreen(state, {}, SettingsLinks({}, {}, {}, {}, {}, {}), Modifier.height(1_400.dp))
    }

    @Test
    fun loading() = captureMenu("loading", SettingsUiState.Loading)

    @Test
    fun menu() = captureMenu("menu", SettingsUiState.Content(basic))

    @Test
    fun advancedMenu() {
        val error = AppError.Storage("settings")
        captureMenu("menu-advanced", SettingsUiState.Content(SettingsSection.entries, isAdvanced = true, error = error))
    }

    // The sections

    private val changed =
        AppSettings.DEFAULT
            .with(Defaults.UI_KEEP_SCREEN_ON, true)
            .flatMap { it.with(Defaults.ALERT_LEASH_DISTANCE_M, 1_500) }
            .flatMap { it.with(Defaults.ALERT_LEASH_CRITICAL_MULTIPLIER, 2.5) }
            .getOrNull() ?: AppSettings.DEFAULT

    private fun captureSection(
        name: String,
        section: SettingsSection,
        height: Dp,
        units: Units = Units.METRIC,
        isAdvanced: Boolean = true,
    ) = capture("section-$name") {
        val rows = section.entries(isAdvanced).map(changed::rowOf)
        SectionScreen(SectionUiState.Content(section, rows, units), {}, {}, Modifier.height(height))
    }

    @Test
    fun sectionLoading() =
        capture("section-loading") {
            SectionScreen(SectionUiState.Loading(SettingsSection.ALERTS), {}, {}, Modifier.height(600.dp))
        }

    @Test
    fun appearance() = captureSection("appearance", SettingsSection.APPEARANCE, 1_100.dp, isAdvanced = false)

    @Test
    fun alerts() = captureSection("alerts", SettingsSection.ALERTS, 2_000.dp)

    @Test
    fun search() = captureSection("search", SettingsSection.SEARCH, 2_300.dp, Units.IMPERIAL)

    @Test
    fun nodes() = captureSection("nodes", SettingsSection.NODES, 2_300.dp)

    @Test
    fun sectionFailure() =
        capture("section-failure") {
            val section = SettingsSection.OUTINGS
            val rows = section.entries(isAdvanced = false).map(changed::rowOf)
            val request = SectionUiEvent.Changed(Defaults.OUTING_INCLUDE_PREVIOUS_MIN, "15")
            val state =
                SectionUiState.Content(
                    section,
                    rows,
                    problem = SettingProblem(AppError.Storage("settings"), request),
                )
            SectionScreen(state, {}, {}, Modifier.height(700.dp))
        }

    // The protocol

    private fun captureProtocol(
        name: String,
        state: ProtocolUiState,
    ) = capture("protocol-$name", isPreview = true) {
        ProtocolScreen(state, {}, ProtocolFiles(), {}, Modifier.height(1_400.dp))
    }

    @Test
    fun protocolLoading() = captureProtocol("loading", ProtocolUiState.Loading)

    @Test
    fun protocol() = captureProtocol("saved", ProtocolUiState.Content(usual, progress = ProtocolProgress.Saved))

    @Test
    fun changedProtocol() {
        val error = ProtocolProgress.Failed(AppError.NotFound("file"), ProtocolUiEvent.ResetConfirmed)
        val other = usual.copy(gattTimeoutSec = 9)
        captureProtocol("changed", ProtocolUiState.Content(other, isForNextStart = true, error))
    }

    private val usual = DefaultProtocolProfile.value
}
