package org.pawtrace.app.diagnostics

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.datastore.FileCrashReports
import org.pawtrace.core.datastore.FileEventLog
import org.pawtrace.core.domain.diagnostics.PhoneInfo
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import javax.inject.Inject

/** Writes down what the app does and why it fails, only in this phone (SDD §17.5). */
class AppDiagnostics
    @Inject
    constructor(
        private val events: FileEventLog,
        private val crashes: FileCrashReports,
        private val settings: SettingsRepository,
        private val logger: Logger,
        private val phone: PhoneInfo,
        private val dispatchers: DispatcherProvider,
        @AppScope private val scope: CoroutineScope,
    ) {
        /** Before anything that can fail. */
        fun start() {
            crashes.watch(onFailure = events::save)
            logger.log(LogLevel.INFO, "app", "Started, version ${phone.app}")
            scope.launch(dispatchers.io) {
                events.run(settings.settings.map { it[Defaults.RETENTION_EVENT_LOG_MAX] }.distinctUntilChanged())
            }
        }
    }
