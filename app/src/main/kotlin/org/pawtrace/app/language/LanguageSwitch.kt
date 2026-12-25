package org.pawtrace.app.language

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppLanguage
import org.pawtrace.core.domain.settings.Defaults
import javax.inject.Inject
import javax.inject.Singleton

/** Gives the app the language of its settings, which can be another one than that of the phone (RF-CFG-04). */
@Singleton
class LanguageSwitch
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: SettingsRepository,
        @AppScope private val scope: CoroutineScope,
    ) {
        private val saved = MutableStateFlow(context.savedLanguage)

        /**
         * The tag with which the screens have to start, and start again if they had another one. It is always
         * empty since version 13, where Android does it on its own.
         */
        val current: StateFlow<String> = saved.asStateFlow()

        fun start() {
            scope.launch {
                settings.settings
                    .map { it[Defaults.UI_LANGUAGE].tag }
                    .distinctUntilChanged()
                    .collect(::use)
            }
        }

        internal fun use(tag: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val manager = context.getSystemService(LocaleManager::class.java)
                val wanted = LocaleList.forLanguageTags(tag)
                if (manager.applicationLocales != wanted) manager.applicationLocales = wanted
            } else {
                context.savedLanguage = tag
                saved.value = tag
            }
        }
    }

private val AppLanguage.tag get() = if (this == AppLanguage.SYSTEM) "" else name.lowercase()
