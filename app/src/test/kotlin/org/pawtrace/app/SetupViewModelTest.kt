package org.pawtrace.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.world.CollarWorld
import org.pawtrace.app.world.NodeSecrets
import org.pawtrace.app.world.SimulatedWorld
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.Worlds
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@RunWith(AndroidJUnit4::class)
class SetupViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings: SettingsRepository = InMemorySettingsRepository()
    private val clock = SystemClock()
    private val dispatchers = DefaultDispatcherProvider()
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val logger = MaskingLogger(SecretMasker()) {}
    private val collars =
        CollarWorld(
            context,
            dispatchers,
            clock,
            settings,
            logger,
            PawTraceStorage.open(context, dispatchers.io),
            NodeSecrets(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value),
            scope,
        )
    private val worlds =
        Worlds(settings, { collars }, SimulatedWorld(context, settings, clock, dispatchers, logger, scope), scope)

    @After
    fun tearDown() = scope.cancel()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30.seconds) { block() } }

    private suspend fun enter(source: AnimalSource): SetupViewModel {
        settings.set(Defaults.DEMO_ANIMAL_SOURCE, source)
        worlds.stage.first { it is Stage.Inside && it.world.isSimulated == (source == AnimalSource.SIMULATOR) }
        return SetupViewModel(worlds, settings)
    }

    private suspend fun SetupViewModel.answer(): SetupStep? {
        while (step.value == null) {
            shadowOf(context.mainLooper).idle()
            delay(10.milliseconds)
        }
        return step.value
    }

    @Test
    fun `without a node, the user says what the app is for and connects one, or leaves it for later`() =
        test {
            val setup = enter(AnimalSource.COLLARS)
            assertEquals(SetupStep.USAGE, setup.answer())
            setup.onNext()
            assertEquals(SetupStep.GATEWAY, setup.answer())
            collars.world.storage.gateways
                .save(Gateway(GatewayId("1"), "Pocket", GatewayTarget.Tcp("127.0.0.1", 1)))
            assertEquals(SetupStep.GATEWAY, setup.answer(), "The user has not seen yet that it works")
            setup.onNext()
            assertEquals(SetupStep.DONE, setup.answer())
            // The next time that the app opens, it goes to the map.
            assertEquals(SetupStep.DONE, SetupViewModel(worlds, settings).answer())
        }

    @Test
    fun `who leaves everything for later is not asked again the next time that the app opens`() =
        test {
            val setup = enter(AnimalSource.COLLARS)
            setup.answer()
            setup.onNext()
            assertEquals(SetupStep.USAGE, SetupViewModel(worlds, settings).answer(), "The steps are not finished")
            setup.onNext()
            shadowOf(context.mainLooper).idle()
            assertEquals(SetupStep.DONE, SetupViewModel(worlds, settings).answer())
        }

    @Test
    fun `who has already said what the app is for is not asked again`() =
        test {
            settings.update { UsageProfiles.choose(UsageProfile.HIKING, it) }
            assertEquals(SetupStep.GATEWAY, enter(AnimalSource.COLLARS).answer())
        }

    @Test
    fun `the demo goes to the map`() = test { assertEquals(SetupStep.DONE, enter(AnimalSource.SIMULATOR).answer()) }
}
