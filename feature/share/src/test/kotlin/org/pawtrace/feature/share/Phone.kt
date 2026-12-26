package org.pawtrace.feature.share

import kotlinx.coroutines.runBlocking
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.backup.AnimalStores
import org.pawtrace.core.domain.backup.BackupStores
import org.pawtrace.core.domain.backup.Backups
import org.pawtrace.core.domain.backup.MapStores
import org.pawtrace.core.domain.export.TrackExport
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.sharing.GroupImport
import org.pawtrace.core.domain.sharing.GroupSharing
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.ImmediateDispatchers
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryCollarCopyRepository
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryHistoryArchive
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.pawtrace.core.testing.fake.nodePins

/**
 * What a phone knows of its group and of its animals.
 *
 * @param files a file goes from one phone to another if both of them have the same ones.
 */
internal class Phone(
    val files: InMemoryTextFiles = InMemoryTextFiles(),
) {
    val subjects = InMemorySubjectRepository()
    val settings = InMemorySettingsRepository()
    val clock = FakeClock(Samples.START)
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    val outings = InMemoryOutingRepository(positions)
    private val groups = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
    val sharing = GroupSharing(groups, settings, subjects, nodes, { null }, ImmediateDispatchers)
    val import = GroupImport(groups, settings, subjects, nodes, clock)
    val export = TrackExport(subjects, outings, positions, settings, files, clock, ImmediateDispatchers)
    val backups =
        Backups(
            BackupStores(
                AnimalStores(
                    subjects,
                    nodes,
                    InMemoryCollarCopyRepository(),
                    InMemoryHistoryArchive(outings, positions),
                    nodePins(),
                ),
                InMemoryGatewayRepository(),
                InMemoryAlertRepository(),
                InMemoryPlaceRepository(),
                MapStores(InMemoryMapSourceRegistry(), MapKeys(InMemorySecretStore())),
                groups,
                settings,
            ),
            files,
            clock,
            ImmediateDispatchers,
        )

    val channel: GroupChannel?
        get() = runBlocking { (groups.read() as AppResult.Ok).value }

    fun createChannel(name: String) = runBlocking { groups.create(name) }

    fun addAnimal(
        name: String,
        collar: Long,
    ) = runBlocking {
        val animal = Samples.subject(name, name)
        subjects.saveSpecies(Samples.DOG)
        subjects.save(animal)
        nodes.update(Node(NodeNum(collar)))
        nodes.assign(animal.id, NodeNum(collar), clock.now())
    }

    /** An outing that goes on, with a position every minute. */
    fun goOut(
        outing: String,
        animals: Map<String, Int>,
    ) = runBlocking {
        outings.start(Outing(OutingId(outing), outing, Samples.START, subjects = animals.keys.map(::SubjectId).toSet()))
        animals.entries.forEachIndexed { index, (animal, minutes) ->
            val collar = NodeNum(1L + index)
            repeat(minutes) {
                val fix = Samples.fix(it, subject = SubjectId(animal))
                positions.ingest(fix.copy(nodeNum = collar, outingId = OutingId(outing)))
            }
        }
    }
}
