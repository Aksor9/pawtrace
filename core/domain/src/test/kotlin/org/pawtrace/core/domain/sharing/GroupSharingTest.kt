package org.pawtrace.core.domain.sharing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.ImmediateDispatchers
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/** Two phones: that of who shares the group, and that of a friend. */
class GroupSharingTest {
    private class Phone {
        val clock = FakeClock(Samples.START)
        val settings = InMemorySettingsRepository()
        val subjects = InMemorySubjectRepository()
        val nodes = InMemoryNodeRepository()
        val groups = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
        val sharing = GroupSharing(groups, settings, subjects, nodes, { null }, ImmediateDispatchers)
        val import = GroupImport(groups, settings, subjects, nodes, clock)

        suspend fun addAnimal(
            name: String,
            node: Int?,
            id: String = name,
        ): Subject {
            val subject = Samples.subject(name, id)
            subjects.saveSpecies(Samples.DOG)
            subjects.save(subject)
            node?.let {
                nodes.update(Node(it.num, publicKey = PublicKey("key-$it")))
                nodes.assign(subject.id, it.num, clock.now())
            }
            return subject
        }

        suspend fun own() = (sharing.own.first() as AppResult.Ok).value

        suspend fun review(content: GroupPackage) = (import.review(content) as AppResult.Ok).value

        suspend fun take(content: GroupPackage) = import.apply(review(content))

        /** The names of the animals, with the collar that each one wears. */
        suspend fun animals(): Map<String, NodeNum?> {
            val worn = nodes.assignments.first().filter { it.isActive }
            return subjects.subjects.first().associate { subject ->
                subject.name to worn.find { it.subjectId == subject.id }?.nodeNum
            }
        }
    }

    private val mine = Phone()
    private val other = Phone()

    @BeforeEach
    fun `my group`() =
        runTest {
            mine.groups.create("Animals")
            mine.addAnimal("Luna", node = 5)
            mine.addAnimal("Kira", node = 6)
        }

    @Test
    fun `what a phone gives`() =
        runTest {
            mine.settings.set(Defaults.PRV_NETWORK_MODE, NetworkMode.ISOLATED)
            mine.settings.set(Defaults.PRV_ISOLATED_PRESET, RadioPreset.SHORT_FAST)
            mine.subjects.saveSpecies(Species(SpeciesId("goat"), "Goat", "paw"))
            mine.subjects.save(Samples.subject("Old").copy(archived = true))
            mine.subjects.save(Samples.subject("Without collar").copy(notes = "Bites", identification = "Chip 123"))

            val content = checkNotNull(mine.own())
            assertEquals(mine.groups.read().getOrNull(), content.channel)
            assertEquals(NetworkMode.ISOLATED to RadioPreset.SHORT_FAST, content.networkMode to content.radioPreset)
            assertEquals(listOf(Samples.DOG), content.species, "Only those of its animals")
            assertEquals(
                mapOf("Kira" to 6.num, "Luna" to 5.num, "Without collar" to null),
                content.animals.associate { it.name to it.node },
            )
            assertEquals(PublicKey("key-5"), content.animals.first { it.name == "Luna" }.publicKey)
            val text = mine.sharing.write(content, password = null)
            assertTrue("Bites" !in text && "Chip" !in text, "They are private")
            assertNull(other.own(), "Without a channel there is nothing to share")
        }

    @Test
    fun `a new phone gets everything, by a code or by a file`() =
        runTest {
            val content = checkNotNull(mine.own())
            val file = mine.sharing.write(content, "correct horse")
            assertEquals(AppResult.Err(AppError.PasswordNeeded), other.sharing.read(QrText.of(file)))
            assertEquals(AppResult.Ok(content), other.sharing.read(QrText.of(file), "correct horse"))
            assertEquals(AppResult.Ok(content), other.sharing.read(file, "correct horse"))

            val review = other.review(content)
            assertNull(review.replacedChannel)
            assertTrue(review.animals.all { it.current == null }, "All of them are new")
            assertEquals(AppResult.Ok(Unit), other.import.apply(review))
            assertEquals(mine.groups.read(), other.groups.read())
            assertEquals(mapOf("Kira" to 6.num, "Luna" to 5.num), other.animals())
            assertEquals(content, other.own(), "It can give the same")
            assertTrue(other.review(content).isEmpty)
        }

    /** The gateway of the friend says another key: maybe it is not that collar (SDD §15.2). */
    @Test
    fun `the key of each collar goes too`() =
        runTest {
            other.take(checkNotNull(mine.own()))
            other.nodes.update(Node(5.num, publicKey = PublicKey("another")))
            val suspects =
                other.nodes.assignments
                    .first()
                    .filter { it.isSuspect }
            assertEquals(listOf(5.num), suspects.map { it.nodeNum })
        }

    @Test
    fun `the user sees what is going to be another way`() =
        runTest {
            other.groups.create("Goats")
            val old = other.addAnimal("Perra", node = 5)
            other.subjects.save(old.copy(color = ColorArgb(0xFF00_0000), notes = "Mine"))
            val content = checkNotNull(mine.own())
            val review = other.review(content)
            assertEquals("Goats", review.replacedChannel)
            assertEquals(false, review.isNetworkChanged)
            val luna = review.animals.first { it.shared.name == "Luna" }
            assertEquals("Perra", luna.current?.name)
            assertEquals(setOf(AnimalChange.NAME, AnimalChange.LOOK), luna.changes)

            other.import.apply(review)
            val saved =
                other.subjects.subjects
                    .first()
                    .first { it.name == "Luna" }
            assertEquals(old.id to "Mine", saved.id to saved.notes, "It keeps its history and its notes")
        }

    @Test
    fun `whose each collar is goes with the group, and the last word is good`() =
        runTest {
            val first = Samples.owned(5.num, Samples.START)
            mine.nodes.saveCollar(first)
            mine.nodes.update(Node(7.num))
            mine.nodes.saveCollar(Samples.owned(7.num, Samples.START))
            val content = checkNotNull(mine.own())
            assertEquals(listOf(first), content.collars, "Only those of its animals")
            assertEquals(AppResult.Ok(content), other.sharing.read(mine.sharing.write(content, password = null)))
            other.take(content)
            assertEquals(listOf(first), other.nodes.collars.first())

            // Its owner sets it up again with another pace.
            val second = first.copy(intervals = TrackerIntervals(300, 60), setUpAt = Samples.START + 1.hours)
            mine.nodes.saveCollar(second)
            val review = other.review(checkNotNull(mine.own()))
            assertEquals(listOf(emptySet(), setOf(AnimalChange.OWNER)), review.animals.map { it.changes })
            assertEquals(second, review.animals.last().collar)
            other.import.apply(review)
            assertEquals(listOf(second), other.nodes.collars.first())

            // Somebody still shares the old one.
            assertTrue(other.review(content).isEmpty)
        }

    /** Many dogs are called Luna. */
    @Test
    fun `the dog of a friend with the same name is another one`() =
        runTest {
            other.addAnimal("Luna", node = 99, id = "that of the friend")
            val content = checkNotNull(mine.own())
            assertTrue(other.review(content).animals.all { it.current == null })
            other.take(content)
            val names =
                other.subjects.subjects
                    .first()
                    .map { it.name }
            assertEquals(listOf("Kira", "Luna", "Luna"), names.sorted())
        }

    @Test
    fun `the animals have changed their collars`() =
        runTest {
            other.take(checkNotNull(mine.own()))
            mine.nodes.assign(Samples.subject("Luna").id, 6.num, mine.clock.now())
            mine.nodes.assign(Samples.subject("Kira").id, 5.num, mine.clock.now())
            val content = checkNotNull(mine.own())
            val review = other.review(content)
            assertTrue(review.animals.all { it.changes == setOf(AnimalChange.COLLAR) && it.leftWithoutCollar == null })
            other.import.apply(review)
            assertEquals(mapOf("Kira" to 5.num, "Luna" to 6.num), other.animals())
        }

    @Test
    fun `an animal of this phone can be left without its collar`() =
        runTest {
            other.addAnimal("Luna", node = null)
            other.addAnimal("Old dog", node = 5)
            val review = other.review(checkNotNull(mine.own()))
            val luna = review.animals.first { it.shared.name == "Luna" }
            assertEquals(setOf(AnimalChange.COLLAR), luna.changes)
            assertEquals("Old dog", luna.leftWithoutCollar?.name)
            other.import.apply(review)
            assertEquals(mapOf("Kira" to 6.num, "Luna" to 5.num, "Old dog" to null), other.animals())
        }

    @Test
    fun `if something fails, the phone keeps its channel`() =
        runTest {
            val content = checkNotNull(mine.own())
            val broken = other.review(content).copy(newSpecies = emptyList())
            assertTrue(other.import.apply(broken) is AppResult.Err, "Nobody knows what a dog is")
            assertEquals(AppResult.Ok(null), other.groups.read())
        }

    @Test
    fun `the links of Meshtastic go first`() =
        runTest {
            val content = checkNotNull(mine.own()).copy(species = emptyList(), animals = emptyList())
            val links = ChannelLinks { text -> AppResult.Ok(content).takeIf { text.startsWith("https") } }
            val sharing =
                with(other) { GroupSharing(groups, settings, subjects, nodes, links, ImmediateDispatchers) }
            assertEquals(AppResult.Ok(content), sharing.read("https://meshtastic.org/e/#abc"))
            assertEquals(AppResult.Err(AppError.DocumentUnreadable), sharing.read("hello"))
            other.take(content)
            assertTrue(other.animals().isEmpty())
        }

    /** Nothing here depends on the time. */
    private companion object {
        val Int.num get() = NodeNum(toLong())
    }
}
