package org.pawtrace.feature.share

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.sharing.GroupImport
import org.pawtrace.core.domain.sharing.GroupSharing
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository

/** What a phone knows of its group. */
internal class Phone {
    val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val settings = InMemorySettingsRepository()
    private val clock = FakeClock(Samples.START)
    private val groups = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
    val sharing = GroupSharing(groups, settings, subjects, nodes, { null }, Now)
    val import = GroupImport(groups, settings, subjects, nodes, clock)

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

    object Now : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
    }
}
