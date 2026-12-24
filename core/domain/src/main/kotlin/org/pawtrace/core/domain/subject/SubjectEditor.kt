package org.pawtrace.core.domain.subject

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PhotoStore
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId

/** Creates, changes and deletes animals, and their photos with them (RF-ANI-01). */
public class SubjectEditor(
    private val subjects: SubjectRepository,
    private val photos: PhotoStore,
    private val nodes: NodeRepository,
    private val clock: Clock,
) {
    /**
     * Saves the animal and what it wears from now on. If only the second part fails, saving again completes
     * it.
     *
     * @param tracker leaves any other animal that has it (RF-ANI-02). `null` if it wears none.
     */
    public suspend fun save(
        subject: Subject,
        tracker: NodeNum?,
    ): AppResult<Unit> =
        subjects.save(subject).also { cleanUp(it) }.flatMap {
            val current = trackerOf(subject.id)
            when {
                tracker != null -> nodes.assign(subject.id, tracker, clock.now())
                current != null -> nodes.unassign(current, clock.now())
                else -> AppResult.Ok(Unit)
            }
        }

    /** What the animal wears is still the same node, although its key has changed (SDD §15.2). */
    public suspend fun trustTracker(num: NodeNum): AppResult<Unit> = nodes.trustNewKey(num, clock.now())

    /** The node that the animal wears now. */
    public suspend fun trackerOf(id: SubjectId): NodeNum? =
        nodes.assignments
            .first()
            .find { it.isActive && it.subjectId == id }
            ?.nodeNum

    /**
     * Takes the animal out of the map and the lists, and keeps its history (RF-ANI-05). Its collar is left
     * free, because otherwise the positions of whoever wears it next would go to an animal that nobody sees.
     */
    public suspend fun archive(subject: Subject): AppResult<Unit> = save(subject.copy(archived = true), tracker = null)

    /** Brings the animal back, without a collar. */
    public suspend fun restore(subject: Subject): AppResult<Unit> = save(subject.copy(archived = false), tracker = null)

    /** Keeps a copy of a picture of the phone, for a form that is not saved yet. */
    public suspend fun addPhoto(source: String): AppResult<String> = photos.add(source)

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
