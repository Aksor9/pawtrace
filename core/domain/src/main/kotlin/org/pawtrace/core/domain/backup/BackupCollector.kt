package org.pawtrace.core.domain.backup

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.HistoryPage
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.MapSource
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
                copies =
                    stores.animals.copies.copies
                        .first(),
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
        val archive = stores.animals.history
        var number = 1
        return archive
            .outings()
            // Nobody else is going to end the one in progress.
            .flatMap { outings -> action(HistoryPart(number, outings.map { it.endedAt(now) })) }
            .flatMap {
                eachPage(archive::userTrack) { page ->
                    // Without any, there is no need to say it.
                    if (page.items.isEmpty()) DONE else action(HistoryPart(++number, track = page.items))
                }
            }.flatMap {
                eachPage(archive::positions) { page ->
                    action(HistoryPart(++number, positions = page.items, isLast = page.next == null))
                }
            }
    }

    private suspend fun <T> eachPage(
        read: suspend (Long?) -> AppResult<HistoryPage<T>>,
        action: suspend (HistoryPage<T>) -> AppResult<Unit>,
    ): AppResult<Unit> {
        var next: Long? = null
        var result: AppResult<Unit>
        do {
            result =
                read(next).flatMap { page ->
                    next = page.next
                    action(page)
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
        val nodes =
            stores.animals.nodes.nodes
                .first()
                .map { it.num }
        return stores.channels.read().flatMap { channel ->
            withKey.keep { stores.maps.keys.read(it) }.flatMap { mapKeys ->
                nodes.keep { stores.animals.pins.read(it) }.map { BackupSecrets(channel, mapKeys, it) }
            }
        }
    }

    /** Only those that this phone has. */
    private suspend fun <K, V : Any> List<K>.keep(read: suspend (K) -> AppResult<V?>): AppResult<Map<K, V>> =
        fold<K, AppResult<Map<K, V>>>(AppResult.Ok(emptyMap())) { result, id ->
            result.flatMap { all -> read(id).map { value -> if (value == null) all else all + (id to value) } }
        }

    private fun PastOuting.endedAt(now: Instant) =
        copy(
            outing = outing.copy(endedAt = outing.endedAt ?: maxOf(now, outing.startedAt)),
            gaps = gaps.map { gap -> gap.copy(endedAt = gap.endedAt ?: maxOf(now, gap.startedAt)) },
        )

    companion object {
        private val DONE = AppResult.Ok(Unit)

        /** Which animals this phone shows, the real ones or those of the demo, says nothing about them. */
        val DEVICE_SETTINGS = setOf(Defaults.DEMO_ANIMAL_SOURCE, Defaults.DEMO_SCENARIO)
    }
}
