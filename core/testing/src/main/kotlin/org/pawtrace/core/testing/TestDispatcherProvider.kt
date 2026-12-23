package org.pawtrace.core.testing

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import org.pawtrace.core.common.DispatcherProvider

/** Runs everything on one test dispatcher, under virtual time. */
public class TestDispatcherProvider(
    dispatcher: TestDispatcher = StandardTestDispatcher(),
) : DispatcherProvider {
    override val main: TestDispatcher = dispatcher
    override val default: TestDispatcher = dispatcher
    override val io: TestDispatcher = dispatcher
}
