package org.pawtrace.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.feature.settings.AboutLinks
import org.pawtrace.feature.settings.PrivacyLinks
import org.pawtrace.feature.settings.SettingsLinks
import org.pawtrace.feature.settings.entry.SettingsSection

@RunWith(AndroidJUnit4::class)
class SettingsNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    private fun openSettings() {
        compose.setContent {
            PawTraceTheme {
                AppNavigation(
                    mapRequest = null,
                    onMapRequest = {},
                    onMapRequestDone = {},
                    FeatureScreens(
                        map = { Text("The map") },
                        crashNotice = {},
                        saveBackup = { Button(it) { Text("Save it") } },
                        settings = { Settings(it) },
                        settingsOf = { section, onBack -> Button(onBack) { Text("Leave ${section.name}") } },
                        usage = { Button(it) { Text("Leave the use") } },
                        protocol = { Button(it) { Text("Leave the protocol") } },
                        privacy = { Privacy(it) },
                        about = { About(it) },
                        works = { onOpenText, onBack ->
                            Column {
                                Button(onBack) { Text("Leave the works") }
                                Button({ onOpenText("Noto Sans", "fonts/OFL.txt") }) { Text("A font") }
                            }
                        },
                        legalText = { title, text, onBack -> Button(onBack) { Text("Close $text of $title") } },
                    ),
                )
            }
        }
        compose.onNode(hasText("More") and isSelectable()).performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
    }

    @Composable
    private fun Settings(links: SettingsLinks) =
        Column {
            Button(links.onBack) { Text("Leave the settings") }
            Button(links.onOpenUsage) { Text("What for") }
            Button({ links.onOpenSection(SettingsSection.ALERTS) }) { Text("Settings of the alerts") }
            Button(links.onOpenProtocol) { Text("How it talks to the nodes") }
            Button(links.onOpenPrivacy) { Text("What it stores") }
            Button(links.onOpenAbout) { Text("What it is") }
        }

    @Composable
    private fun Privacy(links: PrivacyLinks) =
        Column {
            Button(links.onBack) { Text("Leave the privacy") }
            Button(links.onChooseTime) { Text("For how long") }
            Button(links.onSaveBackup) { Text("A copy first") }
        }

    @Composable
    private fun About(links: AboutLinks) =
        Column {
            Button(links.onBack) { Text("Leave the version") }
            Button({ links.onOpenText("PawTrace", "GPL") }) { Text("Its license") }
            Button(links.onOpenWorks) { Text("Other works") }
            Button(links.onOpenPrivacy) { Text("Its privacy") }
        }

    @Test
    fun `the settings lead to their sections and to the protocol`() {
        openSettings()
        for ((link, place) in mapOf(
            "What for" to "Leave the use",
            "Settings of the alerts" to "Leave ALERTS",
            "How it talks to the nodes" to "Leave the protocol",
        )) {
            compose.onNodeWithText(link).performClick()
            compose.onNodeWithText(place).performClick()
        }
        compose.onNodeWithText("Leave the settings").performClick()
        compose.onNodeWithText("Settings").assertExists()
    }

    @Test
    fun `the privacy leads to the time and to the backup`() {
        openSettings()
        val path =
            listOf("What it stores", "For how long", "Leave STORAGE", "A copy first", "Save it", "Leave the privacy")
        path.forEach { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithText("Leave the settings").assertExists()
    }

    @Test
    fun `the page about the app leads to the licenses and to the privacy`() {
        openSettings()
        val path =
            listOf(
                "What it is",
                "Its license",
                "Close GPL of PawTrace",
                "Other works",
                "A font",
                "Close fonts/OFL.txt of Noto Sans",
                "Leave the works",
                "Its privacy",
                "Leave the privacy",
                "Leave the version",
            )
        path.forEach { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithText("Leave the settings").assertExists()
    }
}
