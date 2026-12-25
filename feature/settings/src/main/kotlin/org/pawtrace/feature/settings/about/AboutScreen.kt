package org.pawtrace.feature.settings.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.feature.settings.AboutLinks
import org.pawtrace.feature.settings.Heading
import org.pawtrace.feature.settings.LinkRow
import org.pawtrace.feature.settings.Point
import org.pawtrace.feature.settings.R
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun AboutRoute(
    links: AboutLinks,
    modifier: Modifier = Modifier,
    viewModel: AboutViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AboutScreen(state, links, modifier)
}

@Composable
internal fun AboutScreen(
    state: AboutUiState,
    links: AboutLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.about_title), onBack = links.onBack)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
            Version(state.version)
            Text(stringResource(R.string.about_text))
            Terms()
            Maps(state.mapAuthors)
            Heading(R.string.about_licenses)
        }
        Links(state, links)
    }
}

@Composable
private fun Version(version: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(DesignR.drawable.ic_paw),
            contentDescription = null,
            Modifier.size(LOGO_SIZE),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.about_version, version),
            Modifier.semantics {
                heading()
            },
            style = MaterialTheme.typography.titleLarge,
        )
    }

@Composable
private fun Terms() {
    Heading(DesignR.string.disclaimer_title)
    Text(stringResource(DesignR.string.disclaimer))
    Text(stringResource(DesignR.string.trademark))
    Heading(R.string.about_terms)
    Text(stringResource(DesignR.string.terms))
    Text(stringResource(R.string.about_terms_visible))
    Text(stringResource(R.string.about_terms_rights))
}

@Composable
private fun Maps(authors: List<String>?) {
    if (authors == null) return
    Heading(R.string.about_maps)
    if (authors.isEmpty()) Text(stringResource(R.string.about_no_maps))
    authors.forEach { Point(it) }
}

@Composable
private fun Links(
    state: AboutUiState,
    links: AboutLinks,
) {
    val license = stringResource(R.string.about_app_license)
    val source = stringResource(R.string.about_source_url)
    val browser = LocalUriHandler.current
    LinkRow(license, stringResource(R.string.about_app_license_name)) { links.onOpenText(license, state.license) }
    LinkRow(stringResource(R.string.licenses_title), stringResource(R.string.licenses_summary), links.onOpenWorks)
    LinkRow(stringResource(R.string.about_source), source) { browser.openUri(source) }
    LinkRow(stringResource(R.string.privacy_title), stringResource(R.string.privacy_summary), links.onOpenPrivacy)
}

private val LOGO_SIZE = 40.dp
