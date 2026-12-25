package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.mesh.MeshEvent.QueueReported
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class MeshEventsTest {
    @Test
    fun `when the connection ends with an event that waits, those of the next one arrive`() =
        runTest(timeout = 10.seconds) {
            val events = meshEvents()
            val heard = List(2) { mutableListOf<MeshEvent>() }
            heard.forEach { list ->
                backgroundScope.launch {
                    events.collect {
                        list += it
                        delay(1.seconds)
                    }
                }
            }
            runCurrent()
            events.emit(QueueReported(1))
            runCurrent()
            val connection = launch { listOf(2, 3).forEach { events.emit(QueueReported(it)) } }
            runCurrent()
            connection.cancelAndJoin()

            val next = (4..8).map(::QueueReported)
            next.forEach { events.emit(it) }
            delay(10.seconds)
            heard.forEach { assertEquals(next, it.takeLast(next.size)) }
        }
}
