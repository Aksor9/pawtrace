package org.pawtrace.core.domain.provisioning

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CollarAccessRulesTest {
    private val marta = NodeContact(NodeNum(1), NodeName("Marta", "MRT"), PublicKey("bWFydGE="))
    private val luis = NodeContact(NodeNum(2), NodeName("Luis", "LUI"), PublicKey("bHVpcw=="))
    private val mine = Administrator(marta.publicKey, isMine = true)
    private val other = Administrator(luis.publicKey)

    private fun access(
        owner: NodeContact?,
        vararg administrators: Administrator,
    ) = CollarAccess("Collar", limit = 2, administrators.toList(), owner = owner, own = marta)

    @Test
    fun `the owner can take the others away, but not themselves`() {
        val access = access(marta, mine, other)
        assertTrue(access.canChange)
        assertTrue(access.canRemove(other))
        assertFalse(access.canRemove(mine))
    }

    @Test
    fun `an administrator only decides if nobody is the owner`() {
        assertTrue(access(owner = null, mine, other).canChange)
        val borrowed = access(luis, mine, other)
        assertFalse(borrowed.canChange)
        assertFalse(borrowed.canRemove(other))
    }

    @Test
    fun `without being an administrator, nothing can be changed`() {
        assertFalse(access(marta, other).canChange)
        assertFalse(access(owner = null).canChange)
        assertFalse(CollarAccess("Collar", limit = 2, own = marta).canChange, "The collar has said nothing")
    }

    @Test
    fun `it is full at its limit`() {
        assertFalse(access(marta, mine).isFull)
        assertTrue(access(marta, mine, other).isFull)
    }
}
