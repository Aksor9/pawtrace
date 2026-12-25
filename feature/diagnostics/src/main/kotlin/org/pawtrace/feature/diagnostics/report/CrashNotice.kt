package org.pawtrace.feature.diagnostics.report

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.domain.diagnostics.CrashReports
import org.pawtrace.feature.diagnostics.R
import javax.inject.Inject

/** Tells once, the next time that the user opens the app, that it closed because of a failure (SDD §17.5). */
@Composable
fun CrashNotice(
    onOpenReport: () -> Unit,
    viewModel: CrashNoticeViewModel = hiltViewModel(),
) {
    val isNew by viewModel.isNew.collectAsStateWithLifecycle()
    if (isNew) {
        QuestionDialog(R.string.crash_text, R.string.crash_open, R.string.crash_close, viewModel::onSeen, onOpenReport)
    }
}

@HiltViewModel
class CrashNoticeViewModel
    @Inject
    constructor(
        private val crashes: CrashReports,
    ) : ViewModel() {
        val isNew: StateFlow<Boolean> =
            crashes.last.map { it?.isSeen == false }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun onSeen() {
            viewModelScope.launch { crashes.markSeen() }
        }
    }
