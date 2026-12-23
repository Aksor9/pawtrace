package org.pawtrace.core.common

import kotlinx.coroutines.CoroutineDispatcher

/** Injected dispatchers, so that tests can replace them. */
public interface DispatcherProvider {
    public val main: CoroutineDispatcher
    public val default: CoroutineDispatcher
    public val io: CoroutineDispatcher
}
