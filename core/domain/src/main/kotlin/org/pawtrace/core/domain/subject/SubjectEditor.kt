package org.pawtrace.core.domain.subject

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.PhotoStore
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId

/** Creates, changes and deletes animals, and their photos with them (RF-ANI-01). */
public class SubjectEditor(
    private val subjects: SubjectRepository,
    private val photos: PhotoStore,
) {
    public suspend fun save(subject: Subject): AppResult<Unit> = subjects.save(subject).also { cleanUp(it) }

    /** Its history goes with it. To keep the history, archive it (RF-ANI-05). */
    public suspend fun delete(id: SubjectId): AppResult<Unit> = subjects.delete(id).also { cleanUp(it) }

    /**
     * Deletes the photos that nobody uses: the previous one, and those of the forms that were left without
     * saving. If it can not, the next time will do it, so it does not matter to the user.
     */
    private suspend fun cleanUp(result: AppResult<Unit>) {
        if (result is AppResult.Ok) {
            photos.keepOnly(
                subjects.subjects
                    .first()
                    .mapNotNull { it.photoUri }
                    .toSet(),
            )
        }
    }
}
