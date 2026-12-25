package org.pawtrace.feature.settings.about

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.domain.diagnostics.PhoneInfo
import org.pawtrace.core.domain.legal.LegalTexts
import org.pawtrace.core.domain.map.MapRegionStore
import javax.inject.Inject

@Immutable
data class AboutUiState(
    /** Of the app. */
    val version: String,
    /** Its text, for the screen that shows it. */
    val license: String,
    /** Whom to thank for each map of the phone. `null` until it is known. */
    val mapAuthors: List<String>? = null,
)

/** What the app is and what it is for (SDD §15.4). */
@HiltViewModel
class AboutViewModel
    @Inject
    constructor(
        phone: PhoneInfo,
        texts: LegalTexts,
        maps: MapRegionStore,
    ) : ViewModel() {
        private val initial = AboutUiState(phone.app, texts.appLicense)

        val state: StateFlow<AboutUiState> =
            maps.regions
                .map { regions -> initial.copy(mapAuthors = regions.map { it.look.attribution }.distinct().sorted()) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, initial)
    }
