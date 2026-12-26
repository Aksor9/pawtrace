package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

private val nala = Samples.collarCopy(Samples.NODE, "Nala")
private val luna = Samples.collarCopy(NodeNum(1), "Luna", Samples.START + 1.minutes)
private val bare = CollarCopy(NodeNum(2), NodeConfiguration(), savedAt = Samples.START)

/** The nodes do not have to exist: a copy lasts more than what the phone hears from them. */
public val CollarCopyRepositoryContract: PortContract<CollarCopyRepository> =
    PortContract {
        case("the copies are stored whole, the newest first") { repository ->
            listOf(nala, luna, bare).forEach { repository.save(it).assertOk() }
            assertEquals(listOf(luna, bare, nala), repository.copies.first())
        }
        case("there is one of each collar, the last one") { repository ->
            val newer = Samples.collarCopy(Samples.NODE, "Lana", Samples.START + 1.minutes)
            listOf(nala, newer, nala).forEach { repository.save(it).assertOk() }
            assertEquals(listOf(newer), repository.copies.first())
        }
        case("only a copy that exists can change") { repository ->
            val keys = setOf(PublicKey("b3RoZXI="))
            val at = Samples.START + 5.minutes
            repository.update(Samples.NODE) { it.obeying(keys, at) }.assertOk()
            assertEquals(emptyList(), repository.copies.first())
            repository.save(nala).assertOk()
            repository.update(Samples.NODE) { it.obeying(keys, at) }.assertOk()
            assertEquals(listOf(nala.obeying(keys, at)), repository.copies.first())
        }
    }
