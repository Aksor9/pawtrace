package org.pawtrace.app.world

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.DefaultDispatcherProvider
import org.pawtrace.app.SystemClock
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class WorldsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings: SettingsRepository = InMemorySettingsRepository()
    private val clock = SystemClock()
    private val dispatchers = DefaultDispatcherProvider()
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val problems = mutableListOf<String>()
    private val logger =
        MaskingLogger(SecretMasker()) { if (it.level >= LogLevel.WARN) problems += it.message }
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

    private suspend fun welcome() = worlds.stage.first { it is Stage.Welcome }

    private suspend fun enter(source: AnimalSource): World {
        settings.set(Defaults.DEMO_ANIMAL_SOURCE, source)
        val isSimulated = source == AnimalSource.SIMULATOR
        val stage = worlds.stage.first { it is Stage.Inside && it.world.isSimulated == isSimulated }
        return assertIs<Stage.Inside>(stage).world
    }

    /** What the map sees when all the animals have a position. */
    private suspend fun animals(): List<SubjectStatus> =
        WorldUseCaseModule
            .statusMonitor(worlds, settings, clock)
            .statuses
            .first { all -> all.all { it.position != null } }

    @Test
    fun `the first time there is no world`() =
        runTest {
            welcome()
            assertFailsWith<IllegalStateException> { worlds.current }
        }

    @Test
    fun `the demo starts with animals that have a position`() =
        runTest {
            val world = enter(AnimalSource.SIMULATOR)
            assertIs<ConnectionState.Ready>(world.gateway.connectionState.value)
            val animals = animals()
            assertEquals(3, animals.size)
            // The gateway remembers them from before, and that is not the same as hearing them now.
            assertTrue(animals.all { it.freshness == Freshness.DELAYED })
            assertEquals(3, animals.distinctBy { it.subject.color }.size)
            assertEquals(
                3,
                WorldUseCaseModule
                    .tracks(worlds, settings, clock)
                    .tracks
                    .first()
                    .size,
            )
            assertEquals(emptyList(), problems)
        }

    @Test
    fun `what is simulated does not mix with what is real`() =
        runTest {
            enter(AnimalSource.SIMULATOR)
            animals()
            val real = enter(AnimalSource.COLLARS)
            assertEquals(ConnectionState.Idle, real.gateway.connectionState.value)
            assertEquals(
                emptyList(),
                real.storage.subjects.subjects
                    .first(),
            )
            real.storage.subjects.saveSpecies(Samples.DOG)
            real.storage.subjects.save(Samples.subject("Bimba"))
            enter(AnimalSource.SIMULATOR)
            assertFalse("Bimba" in animals().map { it.subject.name })
        }

    /** As if it were a real one, but only for a while. */
    @Test
    fun `the demo has a new collar to set up, and its channel stays in the demo`() =
        runTest {
            val demo = enter(AnimalSource.SIMULATOR)
            val found = demo.gateway.search(DefaultProtocolProfile.value).first { it.getOrNull()?.isNotEmpty() == true }
            val collar = found.getOrNull().orEmpty().single()
            demo.choice.visit(collar.target)
            demo.gateway.connectionState.first { it is ConnectionState.SettingUp }
            demo.choice.endVisit()
            demo.gateway.connectionState.first { it is ConnectionState.Ready }

            demo.secrets.groups.create("Demo")
            assertEquals(AppResult.Ok(null), enter(AnimalSource.COLLARS).secrets.groups.read())
        }

    @Test
    fun `both worlds start with the species of the catalogue, and keep the changes of the user`() =
        runTest {
            suspend fun World.species() = storage.subjects.species.first { it.isNotEmpty() }
            val initial = initialSpecies(context)
            assertEquals(initial.toSet(), enter(AnimalSource.COLLARS).species().toSet())

            val demo = enter(AnimalSource.SIMULATOR)
            assertEquals(initial.toSet(), demo.species().toSet())
            val used =
                demo.storage.subjects.subjects
                    .first { it.isNotEmpty() }
                    .map { it.speciesId }
                    .toSet()
            assertEquals(setOf(initial.first().id), used, "The animals of the demo are dogs")

            demo.storage.subjects.deleteSpecies(initial.last().id)
            demo.storage.subjects.addMissingSpecies(initial)
            assertEquals(initial.size - 1, demo.species().size)
        }

    @Test
    fun `each demo starts from the beginning`() =
        runTest {
            val first = enter(AnimalSource.SIMULATOR)
            settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.UNDECIDED)
            welcome()
            // The screens of the demo that are still closing can go on reading.
            assertEquals(
                3,
                first.storage.subjects.subjects
                    .first()
                    .size,
            )
            assertEquals(ConnectionState.Ready::class, first.gateway.connectionState.value::class)
            assertNotSame(first.storage, enter(AnimalSource.SIMULATOR).storage)
        }

    @Test
    fun `the user can choose another scenario`() =
        runTest {
            settings.set(Defaults.DEMO_SCENARIO, "herd-100")
            val world = enter(AnimalSource.SIMULATOR)
            assertEquals("demo/herd-100", world.id)
            assertEquals(
                100,
                world.storage.subjects.subjects
                    .first()
                    .size,
            )
        }

    @Test
    fun `a scenario that does not exist any more is the default one`() =
        runTest {
            settings.set(Defaults.DEMO_SCENARIO, "of-another-version")
            assertEquals("demo/demo", enter(AnimalSource.SIMULATOR).id)
            assertEquals(1, problems.size)
        }
}
