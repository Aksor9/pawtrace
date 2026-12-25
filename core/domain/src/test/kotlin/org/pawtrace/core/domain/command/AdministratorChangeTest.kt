package org.pawtrace.core.domain.command

import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals

class AdministratorChangeTest {
    private val keys = listOf("bWFydGE=", "bHVpcw==", "YWxiYQ==", "cGVwZQ==").map(::PublicKey)
    private val marta = keys[0]
    private val luis = keys[1]
    private val alba = keys[2]
    private val pepe = keys[3]

    private fun after(
        type: CommandType,
        key: PublicKey?,
        vararg now: Int,
    ) = CommandRecord(CommandRecordId("1"), Samples.NODE, type, CommandPriority.USER, Samples.START, key = key)
        .administrators(now.map(keys::get).toSet(), limit = 3)

    @Test
    fun `one more, while there is room`() {
        assertEquals(AppResult.Ok(setOf(marta, luis)), after(CommandType.ADD_ADMINISTRATOR, luis, 0))
        assertEquals(AppResult.Ok(setOf(marta, luis, alba)), after(CommandType.ADD_ADMINISTRATOR, alba, 0, 1))
        assertEquals(AppResult.Err(AppError.AdministratorsFull), after(CommandType.ADD_ADMINISTRATOR, pepe, 0, 1, 2))
        assertEquals(AppResult.Ok(keys.take(3).toSet()), after(CommandType.ADD_ADMINISTRATOR, luis, 0, 1, 2), "Again")
    }

    @Test
    fun `one less, but never nobody`() {
        assertEquals(AppResult.Ok(setOf(marta)), after(CommandType.REMOVE_ADMINISTRATOR, luis, 0, 1))
        assertEquals(AppResult.Ok(setOf(marta)), after(CommandType.REMOVE_ADMINISTRATOR, luis, 0), "Somebody did it")
        val error = AppResult.Err(AppError.InvalidInput("administrators"))
        assertEquals(error, after(CommandType.REMOVE_ADMINISTRATOR, marta, 0))
        // A later firmware can have more room, and it has to be possible to take one away.
        assertEquals(AppResult.Ok(keys.drop(1).toSet()), after(CommandType.REMOVE_ADMINISTRATOR, marta, 0, 1, 2, 3))
        assertEquals(AppResult.Err(AppError.InvalidInput("key")), after(CommandType.ADD_ADMINISTRATOR, null, 0))
    }
}
