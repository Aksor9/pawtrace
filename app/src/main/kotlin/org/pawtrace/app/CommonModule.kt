package org.pawtrace.app

import android.content.Context
import android.util.Log
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.pawtrace.app.tracking.AppVisibility
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.LogRecord
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.datastore.DataStoreSettingsRepository
import org.pawtrace.core.datastore.FileEventLog
import org.pawtrace.core.datastore.FileProtocolProfiles
import org.pawtrace.core.datastore.KeystoreSecretStore
import org.pawtrace.core.domain.device.BatterySaver
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfiles
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.location.PhoneBatterySaver
import javax.inject.Qualifier
import javax.inject.Singleton

/** Work that lasts as long as the process, and not as long as a screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
interface CommonModule {
    @Binds
    fun clock(clock: SystemClock): Clock

    @Binds
    fun dispatchers(provider: DefaultDispatcherProvider): DispatcherProvider

    companion object {
        @Provides
        @Singleton
        fun secrets(): SecretMasker = SecretMasker()

        @Provides
        @Singleton
        fun logger(
            secrets: SecretMasker,
            events: FileEventLog,
        ): Logger =
            MaskingLogger(secrets) {
                writeToSystem(it)
                events.write(it)
            }

        @Provides
        @Singleton
        @AppScope
        fun appScope(dispatchers: DispatcherProvider): CoroutineScope =
            CoroutineScope(SupervisorJob() + dispatchers.default)

        @Provides
        @Singleton
        fun protocolProfiles(
            @ApplicationContext context: Context,
            logger: Logger,
            dispatchers: DispatcherProvider,
        ): ProtocolProfiles = FileProtocolProfiles.open(context, logger, dispatchers.io)

        /** That with which the app started. */
        @Provides
        fun protocolProfile(profiles: ProtocolProfiles): ProtocolProfile = profiles.inUse

        @Provides
        fun hardwareRegistry(): HardwareRegistry = JsonHardwareRegistry()

        /** The lifecycle of the process does not count a rotation as leaving the app. */
        @Provides
        fun visibility(): AppVisibility = AppVisibility(ProcessLifecycleOwner.get().lifecycle)

        @Provides
        fun batterySaver(
            @ApplicationContext context: Context,
        ): BatterySaver = PhoneBatterySaver(context)

        /** The database of the user. Each demo has its own one. */
        @Provides
        @Singleton
        fun storage(
            @ApplicationContext context: Context,
            dispatchers: DispatcherProvider,
        ): PawTraceStorage = PawTraceStorage.open(context, dispatchers.io)

        @Provides
        @Singleton
        fun secretStore(
            @ApplicationContext context: Context,
            @AppScope scope: CoroutineScope,
            dispatchers: DispatcherProvider,
            masker: SecretMasker,
            logger: Logger,
        ): SecretStore = KeystoreSecretStore.open(context, scope, dispatchers.io, masker, logger)

        @Provides
        @Singleton
        fun settings(
            @ApplicationContext context: Context,
            @AppScope scope: CoroutineScope,
            logger: Logger,
        ): SettingsRepository = DataStoreSettingsRepository.open(context, scope, logger)
    }
}

private fun writeToSystem(record: LogRecord) {
    val priority =
        when (record.level) {
            LogLevel.DEBUG -> Log.DEBUG
            LogLevel.INFO -> Log.INFO
            LogLevel.WARN -> Log.WARN
            LogLevel.ERROR -> Log.ERROR
        }
    Log.println(priority, "PawTrace/${record.tag}", listOfNotNull(record.message, record.stackTrace).joinToString("\n"))
}
