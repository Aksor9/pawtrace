package org.pawtrace.core.domain.subject

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryPhotoStore
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.Test
import kotlin.test.assertEquals

class SubjectEditorTest {
    private val picture = "content://gallery/1"
    private val subjects = InMemorySubjectRepository()
    private val photos = InMemoryPhotoStore(picture)
    private val editor = SubjectEditor(subjects, photos)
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
            assertEquals(done, editor.save(nala.copy(photoUri = first)))
            assertEquals(setOf(first, second), photos.photos.toSet())

            assertEquals(done, editor.save(nala.copy(photoUri = null)))
            assertEquals(setOf(second), photos.photos.toSet())

            assertEquals(done, editor.delete(bimba.id))
            assertEquals(emptySet(), photos.photos.toSet())
            assertEquals(listOf(nala), subjects.subjects.first())
        }

    @Test
    fun `a failure deletes no photo`() =
        runTest {
            photos.add(picture)
            val expected = AppResult.Err(AppError.NotFound("species"))
            assertEquals(expected, editor.save(Samples.subject("Nala")))
            assertEquals(AppResult.Err(AppError.NotFound("subject")), editor.delete(Samples.subject("Nala").id))
            assertEquals(1, photos.photos.size)
        }
}
