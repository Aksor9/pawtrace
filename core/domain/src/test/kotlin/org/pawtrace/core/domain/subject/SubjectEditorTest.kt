package org.pawtrace.core.domain.subject

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPhotoStore
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

class SubjectEditorTest {
    private val picture = "content://gallery/1"
    private val subjects = InMemorySubjectRepository()
    private val photos = InMemoryPhotoStore(picture)
    private val nodes = InMemoryNodeRepository()
    private val clock = FakeClock()
    private val editor = SubjectEditor(subjects, photos, nodes, clock)
    private val done = AppResult.Ok(Unit)

    @Test
    fun `a photo lasts as long as the animal that uses it`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            val nala = Samples.subject("Nala")
            val bimba = Samples.subject("Bimba")
            // The third one is that of a form that was left without saving.
            val (first, second, _) = List(3) { photos.add(picture).getOrNull().orEmpty() }
            assertEquals(done, subjects.save(bimba.copy(photoUri = second)))
            assertEquals(done, editor.save(nala.copy(photoUri = first), tracker = null))
            assertEquals(setOf(first, second), photos.photos.toSet())

            assertEquals(done, editor.save(nala.copy(photoUri = null), tracker = null))
            assertEquals(setOf(second), photos.photos.toSet())

            assertEquals(done, editor.delete(bimba.id))
            assertEquals(emptySet(), photos.photos.toSet())
            assertEquals(listOf(nala), subjects.subjects.first())
        }

    @Test
    fun `the collar changes only from now on`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            val (collar, spare) = List(2) { NodeNum(it + 1L) }.onEach { nodes.update(Node(it)) }
            val nala = Samples.subject("Nala")
            val bimba = Samples.subject("Bimba")
            val start = clock.now()
            assertEquals(done, editor.save(bimba, collar))
            assertEquals(done, editor.save(nala, spare))

            clock.advanceBy(1.hours)
            assertEquals(done, editor.save(nala.copy(name = "Nala II"), spare))
            assertEquals(done, editor.save(nala, collar))
            assertEquals(null, editor.trackerOf(bimba.id))
            assertEquals(done, editor.save(bimba, tracker = null))
            assertEquals(collar, editor.trackerOf(nala.id))

            clock.advanceBy(1.hours)
            assertEquals(done, editor.save(nala, tracker = null))
            val expected =
                listOf(
                    NodeAssignment(bimba.id, collar, start, start + 1.hours),
                    NodeAssignment(nala.id, spare, start, start + 1.hours),
                    NodeAssignment(nala.id, collar, start + 1.hours, start + 2.hours),
                )
            assertEquals(expected, nodes.assignments.first())
        }

    @Test
    fun `a collar that was forgotten meanwhile is an error, and the animal is saved`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            val nala = Samples.subject("Nala")
            assertEquals(AppResult.Err(AppError.NotFound("node")), editor.save(nala, NodeNum(1)))
            assertEquals(listOf(nala), subjects.subjects.first())
        }

    @Test
    fun `a failure deletes no photo`() =
        runTest {
            photos.add(picture)
            val expected = AppResult.Err(AppError.NotFound("species"))
            assertEquals(expected, editor.save(Samples.subject("Nala"), tracker = null))
            assertEquals(AppResult.Err(AppError.NotFound("subject")), editor.delete(Samples.subject("Nala").id))
            assertEquals(1, photos.photos.size)
        }

    /** RF-ANI-05. */
    @Test
    fun `an archived animal keeps its history but not its collar, and comes back without it`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            val collar = NodeNum(1)
            assertEquals(done, nodes.update(Node(collar)))
            val nala = Samples.subject("Nala")
            assertEquals(done, editor.save(nala, collar))
            assertEquals(done, editor.archive(nala))
            assertEquals(listOf(nala.copy(archived = true)), subjects.subjects.first())
            assertEquals(null, editor.trackerOf(nala.id))
            assertEquals(1, nodes.assignments.first().size)

            assertEquals(done, editor.restore(nala.copy(archived = true)))
            assertEquals(listOf(nala), subjects.subjects.first())
            assertEquals(null, editor.trackerOf(nala.id))
        }
}
