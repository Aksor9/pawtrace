package org.pawtrace.app.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import org.pawtrace.feature.settings.AboutLinks
import org.pawtrace.feature.settings.PrivacyLinks
import org.pawtrace.feature.settings.SettingsLinks
import org.pawtrace.feature.settings.entry.SettingsSection

/** The settings, the privacy and what the app is. */
internal fun NavGraphBuilder.settings(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.Settings> {
        screens.settings(
            SettingsLinks(
                onBack = goBack,
                onOpenUsage = { controller.open(Route.Usage) },
                onOpenSection = { controller.open(Route.SettingsOf(it.name)) },
                onOpenProtocol = { controller.open(Route.Protocol) },
                onOpenPrivacy = { controller.open(Route.Privacy) },
                onOpenAbout = { controller.open(Route.About) },
            ),
        )
    }
    composable<Route.SettingsOf> { entry ->
        screens.settingsOf(SettingsSection.valueOf(entry.toRoute<Route.SettingsOf>().section), goBack)
    }
    composable<Route.Usage> { screens.usage(goBack) }
    composable<Route.Protocol> { screens.protocol(goBack) }
    composable<Route.Privacy> {
        screens.privacy(
            PrivacyLinks(
                onBack = goBack,
                onChooseTime = { controller.open(Route.SettingsOf(SettingsSection.STORAGE.name)) },
                onSaveBackup = { controller.open(Route.SaveBackup) },
            ),
        )
    }
    about(screens, controller, goBack)
}

private fun NavGraphBuilder.about(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    val openText = { title: String, text: String -> controller.open(Route.LegalText(title, text)) }
    composable<Route.About> {
        screens.about(
            AboutLinks(
                onBack = goBack,
                onOpenText = openText,
                onOpenWorks = { controller.open(Route.Works) },
                onOpenPrivacy = { controller.open(Route.Privacy) },
            ),
        )
    }
    composable<Route.Works> { screens.works(openText, goBack) }
    composable<Route.LegalText> { entry ->
        val (title, text) = entry.toRoute<Route.LegalText>()
        screens.legalText(title, text, goBack)
    }
}
