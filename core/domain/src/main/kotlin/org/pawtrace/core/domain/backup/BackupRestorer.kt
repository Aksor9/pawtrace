package org.pawtrace.core.domain.backup

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.domain.settings.SettingsSchema
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.SubjectId

/**
 * Puts a backup in this phone. What has the same identity is replaced, and what the backup does not have stays.
 * Everything can be done twice, so after a failure the user can try again.
 */
internal class BackupRestorer(
    private val stores: BackupStores,
    private val clock: Clock,
) {
    suspend fun restore(content: Backup): AppResult<Unit> =
        // The alerts use the zones and the markers, and the channel is last because it can cut what is heard now.
        animals(content)
            .flatMap { places(content) }
            .flatMap { gateways(content) }
            .flatMap { content.rules.each { stores.alerts.saveRule(it) } }
            .flatMap { maps(content) }
            .flatMap { settings(content.settings) }
            .flatMap { channel(content.secrets) }

    suspend fun restore(part: HistoryPart): AppResult<Unit> =
        with(stores.animals.history) {
            addOutings(part.outings).flatMap { addUserTrack(part.track) }.flatMap { addPositions(part.positions) }
        }

    private suspend fun animals(content: Backup): AppResult<Unit> {
        val subjects = stores.animals.subjects
        val photos = subjects.subjects.first().associate { it.id to it.photoUri }
        return subjects
            .saveSpecies(content.species)
            // The backup has no photos, so those of this phone stay.
            .flatMap { content.animals.each { subjects.save(it.copy(photoUri = photos[it.id])) } }
            .flatMap { content.groups.each { subjects.saveGroup(it) } }
            .flatMap { collars(content.collars) }
            .flatMap { content.owned.each { stores.animals.nodes.saveCollar(it) } }
    }

    private suspend fun collars(collars: Map<SubjectId, Node>): AppResult<Unit> {
        val nodes = stores.animals.nodes
        val worn =
            nodes.assignments
                .first()
                .filter(NodeAssignment::isActive)
                .associate { it.subjectId to it.nodeNum }
        return collars.entries.each { (animal, node) ->
            nodes.update(node).flatMap {
                if (worn[animal] == node.num) DONE else nodes.assign(animal, node.num, clock.now())
            }
        }
    }

    private suspend fun places(content: Backup): AppResult<Unit> =
        stores.places
            .saveGeofences(content.zones)
            .flatMap { content.markers.each { stores.places.saveMarker(it) } }

    /** Those that this phone already reaches in the same way stay as they are, with their own name. */
    private suspend fun gateways(content: Backup): AppResult<Unit> {
        val known = stores.gateways.gateways.first()
        return content.gateways
            .filter { new -> known.none { it.target == new.target && it.id != new.id } }
            .each { stores.gateways.save(it) }
    }

    private suspend fun maps(content: Backup): AppResult<Unit> {
        val known =
            stores.maps.sources.sources
                .first()
                .map { it.id }
                .toSet()
        return content.mapSources
            .filter { it.id !in known }
            // The user accepted them when they added the source.
            .each { stores.maps.sources.add(it, areTermsAccepted = true) }
            .flatMap {
                content.secrets.mapKeys.entries
                    .each { (id, key) -> stores.maps.keys.save(id, key) }
            }
    }

    private suspend fun settings(wanted: AppSettings): AppResult<Unit> {
        val current = stores.settings.settings.first()
        return SettingsSchema.settings
            .filter { it !in BackupCollector.DEVICE_SETTINGS && isDifferent(it, current, wanted) }
            .each { copy(it, wanted) }
    }

    private fun isDifferent(
        setting: Setting<*>,
        current: AppSettings,
        wanted: AppSettings,
    ) = current.isChanged(setting) != wanted.isChanged(setting) || current[setting] != wanted[setting]

    private suspend fun <T : Any> copy(
        setting: Setting<T>,
        wanted: AppSettings,
    ): AppResult<Unit> =
        with(stores.settings) { if (wanted.isChanged(setting)) set(setting, wanted[setting]) else reset(setting) }

    private suspend fun channel(secrets: BackupSecrets): AppResult<Unit> {
        val wanted = secrets.channel ?: return DONE
        return stores.channels.read().flatMap { if (it == wanted) DONE else stores.channels.join(wanted).map { } }
    }
}

private val DONE = AppResult.Ok(Unit)

/** Stops at the first one that fails. */
private inline fun <T> Iterable<T>.each(action: (T) -> AppResult<Unit>): AppResult<Unit> =
    fold<T, AppResult<Unit>>(DONE) { result, one -> result.flatMap { action(one) } }
