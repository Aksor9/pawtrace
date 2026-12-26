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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.pawtrace.app.AppScope
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.SettingsRepository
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

        /** One thing at a time, or an old choice could look like a new one of the other place. */
        private val turn = Mutex()

        fun start() {
            scope.launch {
                adoptThatOfThePhone()
                settings.settings
                    .map { it[Defaults.UI_LANGUAGE] }
                    .distinctUntilChanged()
                    .collect(::use)
            }
        }

        /**
         * Since version 13, the settings of the phone have the language of each app. Android starts the screens
         * again when the user changes it there, so they ask for this.
         */
        fun followPhone() {
            scope.launch { adoptThatOfThePhone() }
        }

        internal suspend fun use(tag: String) =
            turn.withLock {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val manager = context.getSystemService(LocaleManager::class.java)
                    val wanted = LocaleList.forLanguageTags(tag)
                    context.languageGiven = tag
                    if (manager.applicationLocales != wanted) manager.applicationLocales = wanted
                } else {
                    context.savedLanguage = tag
                    saved.value = tag
                }
            }

        /** Only if it is not the one that the app gave: then the user has chosen it there. */
        private suspend fun adoptThatOfThePhone() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
            turn.withLock {
                val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
                val chosen = if (locales.isEmpty) "" else locales[0].toLanguageTag()
                if (chosen != context.languageGiven) {
                    val result = settings.set(Defaults.UI_LANGUAGE, chosen)
                    if (result is AppResult.Ok) context.languageGiven = chosen
                }
            }
        }
    }
