package org.pawtrace.core.mapui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.testing.TestLifecycleOwner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class MapLifecycleTest {
    private val calls = mutableListOf<String>()
    private val map =
        object : MapLifecycleCallbacks {
            override fun onStart() = record("start")

            override fun onResume() = record("resume")

            override fun onPause() = record("pause")

            override fun onStop() = record("stop")

            override fun onDestroy() = record("destroy")

            override fun onLowMemory() = record("low memory")
        }

    private fun record(call: String) {
        calls += call
    }

    private val owner = TestLifecycleOwner(Lifecycle.State.RESUMED, UnconfinedTestDispatcher())
    private val lifecycle = MapLifecycle(map)

    @Test
    fun `a map that arrives late catches up`() {
        owner.lifecycle.addObserver(lifecycle)
        assertEquals(listOf("start", "resume"), calls)
    }

    @Test
    fun `it follows the screen to the background and back`() {
        owner.lifecycle.addObserver(lifecycle)
        calls.clear()
        owner.currentState = Lifecycle.State.CREATED
        owner.currentState = Lifecycle.State.RESUMED
        assertEquals(listOf("pause", "stop", "start", "resume"), calls)
    }

    @Test
    fun `a map that leaves a visible screen stops before it is destroyed`() {
        owner.lifecycle.addObserver(lifecycle)
        calls.clear()
        owner.lifecycle.removeObserver(lifecycle)
        lifecycle.release()
        assertEquals(listOf("pause", "stop", "destroy"), calls)
    }

    @Test
    fun `it is destroyed only once`() {
        owner.lifecycle.addObserver(lifecycle)
        owner.currentState = Lifecycle.State.DESTROYED
        lifecycle.release()
        assertEquals(1, calls.count { it == "destroy" })
    }

    @Test
    fun `a map that was never seen is destroyed too`() {
        lifecycle.release()
        assertEquals(listOf("destroy"), calls)
    }
}
