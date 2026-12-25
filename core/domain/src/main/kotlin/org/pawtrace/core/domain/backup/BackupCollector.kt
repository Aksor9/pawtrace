package org.pawtrace.core.domain.backup

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Reads what goes into a backup. */
internal class BackupCollector(
    private val stores: BackupStores,
    private val clock: Clock,
) {
    suspend fun content(
        withSecrets: Boolean,
        withHistory: Boolean,
    ): AppResult<Backup> {
        val own =
            stores.maps.sources.own
                .first()
        val sources =
            stores.maps.sources.sources
                .first()
        val collars = collars()
        val worn = collars.values.map { it.num }
        return secrets(sources, withSecrets).map { secrets ->
            Backup(
                createdAt = clock.now(),
                settings = DEVICE_SETTINGS.fold(stores.settings.settings.first()) { all, one -> all.reset(one) },
                species =
                    stores.animals.subjects.species
                        .first(),
                animals =
                    stores.animals.subjects.subjects
                        .first(),
                groups =
                    stores.animals.subjects.groups
                        .first(),
                collars = collars,
                owned =
                    stores.animals.nodes.collars
                        .first()
                        .filter { it.node in worn },
                gateways =
                    stores.gateways.gateways
                        .first()
                        .filter { it.target !is GatewayTarget.Simulated },
                rules = stores.alerts.rules.first(),
                zones = stores.places.geofences.first(),
                markers = stores.places.markers.first(),
                mapSources = sources.filter { it.id in own },
                secrets = secrets,
                hasHistory = withHistory,
            )
        }
    }

    /** One piece after another, until [action] fails. */
    suspend fun history(action: suspend (HistoryPart) -> AppResult<Unit>): AppResult<Unit> {
        val now = clock.now()
        var number = 1
        var result =
            stores.animals.history.outings().flatMap { outings ->
                // Nobody else is going to end the one in progress.
                action(HistoryPart(number, outings.map { it.endedAt(now) }))
            }
        var next: Long? = null
        do {
            number++
            result =
                result.flatMap { stores.animals.history.positions(next) }.flatMap { page ->
                    next = page.next
                    action(HistoryPart(number, positions = page.fixes, isLast = page.next == null))
                }
        } while (result is AppResult.Ok && next != null)
        return result
    }

    private suspend fun collars(): Map<SubjectId, Node> {
        val nodes =
            stores.animals.nodes.nodes
                .first()
                .associateBy { it.num }
        return stores.animals.nodes.assignments
            .first()
            .filter(NodeAssignment::isActive)
            .associate { worn ->
                val node = nodes[worn.nodeNum] ?: Node(worn.nodeNum)
                // The key that the user trusts, and not another one that has appeared later.
                worn.subjectId to node.copy(publicKey = worn.publicKey ?: node.publicKey)
            }
    }

    private suspend fun secrets(
        sources: List<MapSource>,
        withSecrets: Boolean,
    ): AppResult<BackupSecrets> {
        if (!withSecrets) return AppResult.Ok(BackupSecrets())
        val withKey = sources.filter { it.policy.requiresApiKey }.map { it.id }
        return stores.channels.read().flatMap { channel -> mapKeys(withKey).map { BackupSecrets(channel, it) } }
    }

    private suspend fun mapKeys(ids: List<MapSourceId>): AppResult<Map<MapSourceId, Secret>> =
        ids.fold<MapSourceId, AppResult<Map<MapSourceId, Secret>>>(AppResult.Ok(emptyMap())) { result, id ->
            result.flatMap { keys ->
                stores.maps.keys.read(id).map { key ->
                    if (key ==
                        null
                    ) {
                        keys
                    } else {
                        keys + (id to key)
                    }
                }
            }
        }

    private fun PastOuting.endedAt(now: Instant) =
        copy(
            outing = outing.copy(endedAt = outing.endedAt ?: maxOf(now, outing.startedAt)),
            gaps = gaps.map { gap -> gap.copy(endedAt = gap.endedAt ?: maxOf(now, gap.startedAt)) },
        )

    companion object {
        /** Which animals this phone shows, the real ones or those of the demo, says nothing about them. */
        val DEVICE_SETTINGS = setOf(Defaults.DEMO_ANIMAL_SOURCE, Defaults.DEMO_SCENARIO)
    }
}
