package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.UserLocation
import kotlin.time.Duration

/** Emits the locations that the test gives to [deliver]. */
public class FakeLocationSource : LocationSource {
    private val delivered = MutableSharedFlow<UserLocation>()

    override val availability: MutableStateFlow<LocationAvailability> =
        MutableStateFlow(LocationAvailability.AVAILABLE)

    /** Whether someone collects, that is, whether a real GPS would be on. */
    public val isOn: Boolean get() = delivered.subscriptionCount.value > 0

    override fun locations(interval: Duration): Flow<UserLocation> = delivered

    public suspend fun deliver(location: UserLocation): Unit = delivered.emit(location)
}

/** Emits the headings that the test gives to [deliver]. */
public class FakeHeadingSource : HeadingSource {
    private val delivered = MutableSharedFlow<Heading>()

    /** Whether someone collects, that is, whether a real compass would be on. */
    public val isOn: Boolean get() = delivered.subscriptionCount.value > 0

    override val headings: Flow<Heading> = delivered

    public suspend fun deliver(heading: Heading): Unit = delivered.emit(heading)
}
