package org.pawtrace.app.diagnostics

import android.content.Context
import android.os.Build
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.pawtrace.app.BuildConfig
import org.pawtrace.app.world.Worlds
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.datastore.FileCrashReports
import org.pawtrace.core.datastore.FileEventLog
import org.pawtrace.core.domain.diagnostics.CrashReports
import org.pawtrace.core.domain.diagnostics.EventLog
import org.pawtrace.core.domain.diagnostics.PacketLog
import org.pawtrace.core.domain.diagnostics.PhoneInfo
import org.pawtrace.core.domain.diagnostics.SupportLogs
import org.pawtrace.core.domain.diagnostics.SupportRecords
import org.pawtrace.core.domain.diagnostics.SupportReport
import org.pawtrace.core.domain.repository.SettingsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DiagnosticsModule {
    @Provides
    fun phone(): PhoneInfo =
        PhoneInfo(
            app = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})",
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            system = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )

    @Provides
    @Singleton
    fun eventFile(
        @ApplicationContext context: Context,
        clock: Clock,
    ): FileEventLog = FileEventLog.open(context, clock)

    @Provides
    fun events(file: FileEventLog): EventLog = file

    @Provides
    @Singleton
    fun crashFile(
        @ApplicationContext context: Context,
        phone: PhoneInfo,
        secrets: SecretMasker,
        clock: Clock,
        dispatchers: DispatcherProvider,
    ): FileCrashReports = FileCrashReports.open(context, phone.app, secrets, clock, dispatchers.io)

    @Provides
    fun crashes(file: FileCrashReports): CrashReports = file

    @Provides
    fun packets(worlds: Worlds): PacketLog = worlds.current.storage.packets

    @Provides
    fun logs(
        events: EventLog,
        crashes: CrashReports,
        packets: PacketLog,
    ): SupportLogs = SupportLogs(events, crashes, packets)

    @Provides
    fun report(
        worlds: Worlds,
        logs: SupportLogs,
        settings: SettingsRepository,
        phone: PhoneInfo,
        secrets: SecretMasker,
        clock: Clock,
    ): SupportReport {
        val world = worlds.current
        val records = SupportRecords(world.storage.nodes, world.storage.positions, settings)
        return SupportReport(logs, records, world.gateway, phone, secrets, clock)
    }
}
