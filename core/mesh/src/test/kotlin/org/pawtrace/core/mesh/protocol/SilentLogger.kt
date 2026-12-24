package org.pawtrace.core.mesh.protocol

import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger

internal object SilentLogger : Logger {
    override fun log(
        level: LogLevel,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) = Unit
}
