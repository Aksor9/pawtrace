package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.pawtrace.core.domain.diagnostics.CrashReport
import org.pawtrace.core.domain.diagnostics.CrashReports
import org.pawtrace.core.domain.diagnostics.EventLog
import org.pawtrace.core.domain.diagnostics.LoggedEvent

/** A test puts in it what the app did. */
public class FakeEventLog : EventLog {
    override val events: MutableStateFlow<List<LoggedEvent>> = MutableStateFlow(emptyList())
}

public class FakeCrashReports : CrashReports {
    override val last: MutableStateFlow<CrashReport?> = MutableStateFlow(null)

    override suspend fun markSeen(): Unit = last.update { it?.copy(isSeen = true) }
}
