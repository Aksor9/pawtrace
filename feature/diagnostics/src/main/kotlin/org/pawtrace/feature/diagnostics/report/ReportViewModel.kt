package org.pawtrace.feature.diagnostics.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.diagnostics.CrashReports
import org.pawtrace.core.domain.diagnostics.SupportReport
import org.pawtrace.core.domain.file.TextFiles
import javax.inject.Inject

/** The report stays as the user read it: what happens later is not in it. */
@HiltViewModel
class ReportViewModel
    @Inject
    constructor(
        private val report: SupportReport,
        private val crashes: CrashReports,
        private val files: TextFiles,
        private val dispatchers: DispatcherProvider,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(ReportUiState())
        val state: StateFlow<ReportUiState> = mutableState.asStateFlow()

        init {
            viewModelScope.launch {
                val crash = crashes.last.first()
                mutableState.update { it.copy(failedAt = crash?.at) }
                if (crash != null) crashes.markSeen()
                mutableState.map { it.withPlaces }.distinctUntilChanged().collectLatest(::write)
            }
        }

        fun onEvent(event: ReportUiEvent) {
            when (event) {
                is ReportUiEvent.PlacesChanged -> {
                    mutableState.update {
                        it.copy(lines = null, withPlaces = event.withPlaces, progress = ReportProgress.None)
                    }
                }

                is ReportUiEvent.FileChosen -> {
                    save(event.address)
                }
            }
        }

        private suspend fun write(withPlaces: Boolean) {
            val lines = withContext(dispatchers.default) { report.write(withPlaces).trimEnd().lines() }
            mutableState.update { it.copy(lines = lines) }
        }

        private fun save(address: String) {
            viewModelScope.launch {
                // Android can close the app while the user chooses the file. Then it is written again.
                val lines = mutableState.map { it.lines }.first { it != null }.orEmpty()
                val result = files.write(address, lines.joinToString("") { "$it\n" })
                val progress =
                    when (result) {
                        is AppResult.Ok -> ReportProgress.Saved(address)
                        is AppResult.Err -> ReportProgress.Failed(result.error)
                    }
                mutableState.update { it.copy(progress = progress) }
            }
        }
    }
