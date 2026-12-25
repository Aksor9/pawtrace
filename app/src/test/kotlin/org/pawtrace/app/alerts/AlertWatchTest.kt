package org.pawtrace.app.alerts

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
import org.pawtrace.app.DefaultDispatcherProvider
import org.pawtrace.app.SystemClock
import org.pawtrace.app.world.CollarWorld
import org.pawtrace.app.world.NodeSecrets
import org.pawtrace.app.world.SimulatedWorld
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.Worlds
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.alert.DefaultAlertRules
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.AutoSearch
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.FakeTerrain
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@RunWith(AndroidJUnit4::class)
class AlertWatchTest {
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
    private val notifier = FakeNotifier()
    private val actions = AlertActions(worlds, notifier, JsonHardwareRegistry(), clock)

    private val alert = AlertEvent(AlertEventId("1"), RuleId("stale"), Severity.CRITICAL, clock.now())

    @After
    fun tearDown() = scope.cancel()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30.seconds) { block() } }

    private suspend fun enter(source: AnimalSource): PawTraceStorage {
        settings.set(Defaults.DEMO_ANIMAL_SOURCE, source)
        val isSimulated = source == AnimalSource.SIMULATOR
        val stage = worlds.stage.first { it is Stage.Inside && it.world.isSimulated == isSimulated }
        return (stage as Stage.Inside).world.storage
    }

    private suspend fun eventually(condition: suspend () -> Boolean) {
        while (!condition()) delay(10.milliseconds)
    }

    @Test
    fun `the animals of the user and those of the demo have the same rules`() =
        test {
            AlertWatch(worlds, notifier, FakeBatterySaver(), FakeTerrain(), settings, clock, logger, scope).start()
            for (source in listOf(AnimalSource.COLLARS, AnimalSource.SIMULATOR)) {
                val rules = enter(source).alerts.rules.first { it.size == DefaultAlertRules.all.size }
                assertEquals(DefaultAlertRules.all.toSet(), rules.toSet())
            }
        }

    @Test
    fun `the answer of the user is stored, and the notification goes away`() =
        test {
            val alerts = enter(AnimalSource.COLLARS).alerts
            alerts.record(alert)
            notifier.show(AlertNotification(alert))
            assertTrue(actions.isPending(alert.id).first())
            actions.acknowledge(alert.id)
            assertNotNull(
                alerts.events
                    .first()
                    .single()
                    .acknowledgedAt,
            )
            assertFalse(actions.isPending(alert.id).first())
            assertEquals(emptyList(), notifier.shown)
        }

    @Test
    fun `an answer without animals to watch does nothing`() =
        test {
            actions.acknowledge(alert.id)
            assertFalse(actions.isPending(alert.id).first())
        }

    /** The simulated collars are of a model that rests after it answers. */
    @Test
    fun `an alert can ask the collar of its animal`() =
        test {
            assertEquals(AppResult.Err(AppError.NotFound("collar")), actions.requestPosition(SubjectId("nobody")))
            val demo = enter(AnimalSource.SIMULATOR)
            val worn =
                demo.nodes.assignments
                    .first()
                    .first()
            assertEquals(AppResult.Ok(Unit), actions.requestPosition(worn.subjectId))
            val command =
                demo.commands
                    .latest(worn.nodeNum)
                    .first()
                    .single()
            assertEquals(CommandType.REQUEST_POSITION to CommandPriority.SEARCH, command.type to command.priority)
        }

    @Test
    fun `a critical alert makes the collar faster, if the user wants`() =
        test {
            settings.set(Defaults.CMD_SEARCH_MODE_AUTO_ON_CRITICAL, AutoSearch.ALWAYS)
            val demo = enter(AnimalSource.SIMULATOR)
            val worn =
                demo.nodes.assignments
                    .first()
                    .first()
            AlertWatch(worlds, notifier, FakeBatterySaver(), FakeTerrain(), settings, clock, logger, scope).start()
            var number = 0
            // It only counts those that come after it has started.
            eventually {
                val id = AlertEventId("urgent ${number++}")
                demo.alerts.record(alert.copy(id = id, subjectId = worn.subjectId, triggeredAt = clock.now()))
                demo.intervals
                    .find(worn.nodeNum)
                    .getOrNull()
                    ?.searchLeft(clock.now()) != null
            }
        }

    /** The scenario brings the positions of the animals. */
    @Test
    fun `when an outing ends, it works out what each animal did`() =
        test {
            val demo = enter(AnimalSource.SIMULATOR)
            val animals = demo.subjects.subjects.first()
            val outing = Outing(OutingId("demo"), "Demo", clock.now(), subjects = animals.map { it.id }.toSet())
            demo.outings.start(outing)
            AlertWatch(worlds, notifier, FakeBatterySaver(), FakeTerrain(), settings, clock, logger, scope).start()
            eventually {
                demo.positions
                    .ofOuting(outing.id)
                    .first()
                    .isNotEmpty()
            }
            demo.outings.finish(outing.id, clock.now())
            eventually {
                demo.activities
                    .ofOuting(outing.id)
                    .first()
                    ?.animals
                    ?.size == animals.size
            }
        }

    @Test
    fun `the alerts of the demo end with it`() =
        test {
            val demo = enter(AnimalSource.SIMULATOR)
            val battery = DefaultAlertRules.all.filterIsInstance<AlertRule.LowBattery>().single()
            demo.alerts.saveRule(battery.copy(thresholdPct = 90))
            val collar =
                demo.nodes.assignments
                    .first()
                    .first()
                    .nodeNum
            demo.nodes.update(Node(collar, batteryPct = 40))
            AlertWatch(worlds, notifier, FakeBatterySaver(), FakeTerrain(), settings, clock, logger, scope).start()
            eventually { notifier.shown.isNotEmpty() }
            enter(AnimalSource.COLLARS)
            eventually { notifier.shown.isEmpty() }
        }
}
