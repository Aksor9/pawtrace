package org.pawtrace.feature.onboarding

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.designsystem.R as DesignR

/** The first screen (UJ-01). It has nowhere to go: the app shows the map once the user has decided. */
@Composable
fun WelcomeRoute(
    modifier: Modifier = Modifier,
    viewModel: WelcomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    WelcomeScreen(state, viewModel::onSourceChosen, modifier)
}

@Composable
internal fun WelcomeScreen(
    state: WelcomeUiState,
    onSourceChosen: (AnimalSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The buttons are at the end of the same page: with a small screen or a large font, whoever decides has
    // gone past the disclaimer.
    BoxWithConstraints(modifier.safeDrawingPadding()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(Spacing.Large), Arrangement.spacedBy(Spacing.Medium)) { Presentation() }
            Choices(state, onSourceChosen)
        }
    }
}

@Composable
private fun Presentation() {
    Icon(
        painterResource(DesignR.drawable.ic_paw),
        contentDescription = null,
        Modifier
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
            .padding(Spacing.Medium)
            .size(LOGO_SIZE),
        tint = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    Text(
        stringResource(R.string.onboarding_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
    Fact(DesignR.drawable.ic_signal, R.string.collars)
    Fact(DesignR.drawable.ic_locate, R.string.map)
    Fact(DesignR.drawable.ic_animals, R.string.hardware)
    Disclaimer()
    Text(
        stringResource(DesignR.string.trademark),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Fact(
    @DrawableRes icon: Int,
    @StringRes text: Int,
) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
    Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Text(stringResource(text))
}

/** SDD §15.4. It goes before the user decides anything. */
@Composable
private fun Disclaimer() =
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
            Icon(
                painterResource(DesignR.drawable.ic_warning),
                contentDescription = null,
                tint = PawTraceTheme.status.delayed,
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
                Text(
                    stringResource(DesignR.string.disclaimer_title),
                    Modifier.semantics {
                        heading()
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(DesignR.string.disclaimer))
                Text(stringResource(DesignR.string.terms))
            }
        }
    }

@Composable
private fun Choices(
    state: WelcomeUiState,
    onSourceChosen: (AnimalSource) -> Unit,
) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.Large, vertical = Spacing.Small),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    state.error?.let {
        Text(
            stringResource(it.message),
            Modifier.padding(bottom = Spacing.Small),
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
    }
    ActionButtonLarge(
        stringResource(R.string.onboarding_demo),
        { onSourceChosen(AnimalSource.SIMULATOR) },
        Modifier.fillMaxWidth(),
        enabled = !state.isStarting,
    )
    Text(
        stringResource(R.string.demo_hint),
        Modifier.padding(top = Spacing.XSmall),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
    )
    TextButton(
        { onSourceChosen(AnimalSource.COLLARS) },
        Modifier.heightIn(min = TouchTarget.Critical),
        enabled = !state.isStarting,
    ) {
        Text(stringResource(R.string.collars_start), style = MaterialTheme.typography.titleMedium)
    }
}

private val LOGO_SIZE = 40.dp
