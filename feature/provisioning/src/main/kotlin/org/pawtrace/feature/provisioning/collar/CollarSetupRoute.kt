package org.pawtrace.feature.provisioning.collar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.phone.rememberPhoneSettings

@Composable
fun CollarSetupRoute(
    links: CollarSetupLinks,
    modifier: Modifier = Modifier,
    viewModel: CollarSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val change = rememberPhoneSettings()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onEvent(CollarSetupUiEvent.Shown) }
    CollarSetupScreen(
        state,
        viewModel::onEvent,
        onSolve = { action -> change(action) { viewModel.onEvent(CollarSetupUiEvent.SearchClicked) } },
        links,
        modifier,
    )
}
