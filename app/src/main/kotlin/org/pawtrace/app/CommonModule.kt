package org.pawtrace.app

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider

@Module
@InstallIn(SingletonComponent::class)
interface CommonModule {
    @Binds
    fun clock(clock: SystemClock): Clock

    @Binds
    fun dispatchers(provider: DefaultDispatcherProvider): DispatcherProvider
}
