package org.pawtrace.core.domain.provisioning

import org.junit.jupiter.api.Test
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CollarCheckTest {
    private val all = CollarCheck(isHeard = true, obeys = true, position = Samples.fix(minute = 0), isOver = true)

    @Test
    fun `it says the first thing to look at`() {
        assertNull(all.problem)
        assertEquals(CollarProblem.NO_POSITION, all.copy(position = null).problem)
        assertEquals(CollarProblem.NO_ORDERS, all.copy(obeys = false).problem)
        assertEquals(CollarProblem.NOT_HEARD, CollarCheck(isOver = true).problem)
    }

    @Test
    fun `while there is time there is no problem`() {
        assertNull(CollarCheck().problem)
        assertNull(all.copy(position = null, isOver = false).problem)
    }
}
