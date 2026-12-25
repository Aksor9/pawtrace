package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Where a gateway leaves its events. If a listener is slow, the gateway waits and nothing is lost.
 *
 * It has room for one event because of a [fault of kotlinx.coroutines 1.11](https://github.com/Kotlin/kotlinx.coroutines/issues/4759).
 * Without any room, if the connection ends while an event waits, the listeners lose the next one or never get
 * another. Version 1.12 corrects it.
 */
public fun meshEvents(): MutableSharedFlow<MeshEvent> = MutableSharedFlow(extraBufferCapacity = 1)
