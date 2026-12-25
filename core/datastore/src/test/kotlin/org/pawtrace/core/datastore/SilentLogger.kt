package org.pawtrace.core.datastore

import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker

internal val SilentLogger: Logger = MaskingLogger(SecretMasker()) {}
