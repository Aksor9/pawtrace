package org.pawtrace.core.domain.device

import kotlinx.coroutines.flow.Flow

/** Battery saver of the phone, which the user or the phone itself turns on. */
public interface BatterySaver {
    public val isOn: Flow<Boolean>
}
