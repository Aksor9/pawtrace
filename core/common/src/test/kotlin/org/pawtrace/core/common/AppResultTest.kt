package org.pawtrace.core.common

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppResultTest {
    private val ok: AppResult<Int> = AppResult.Ok(2)
    private val err: AppResult<Int> = AppResult.Err(AppError.NotConnected)

    @Test
    fun `map transforms only a value`() {
        assertEquals(AppResult.Ok(4), ok.map { it * 2 })
        assertEquals(err, err.map { it * 2 })
    }

    @Test
    fun `flatMap chains and stops at the first error`() {
        val timeout = AppResult.Err(AppError.Timeout("read"))
        assertEquals(AppResult.Ok("2"), ok.flatMap { AppResult.Ok(it.toString()) })
        assertEquals(timeout, ok.flatMap { timeout })
        assertEquals(err, err.flatMap { timeout })
    }

    @Test
    fun `recover replaces only an error`() {
        assertEquals(ok, ok.recover { 0 })
        assertEquals(AppResult.Ok(0), err.recover { 0 })
    }

    @Test
    fun `getOrNull drops the error`() {
        assertEquals(2, ok.getOrNull())
        assertNull(err.getOrNull())
    }

    @Test
    fun `error codes are unique and give the message key`() {
        val errors =
            listOf(
                AppError.NotConnected,
                AppError.GatewayUnreachable,
                AppError.BluetoothOff,
                AppError.BluetoothNotAllowed,
                AppError.WrongPin,
                AppError.PairingOutdated,
                AppError.NotAGateway,
                AppError.FirmwareTooOld,
                AppError.RegionNotSet,
                AppError.LocalNetworkNotAllowed,
                AppError.SearchFailed(1),
                AppError.LocationNotAllowed,
                AppError.LocationOff,
                AppError.NoChannel,
                AppError.NotAuthorized,
                AppError.Refused("x"),
                AppError.Timeout("x"),
                AppError.InvalidInput("x"),
                AppError.Storage("x"),
                AppError.Unexpected("x"),
            )
        assertEquals(errors.size, errors.distinctBy { it.code }.size)
        assertEquals("error_con_001", AppError.NotConnected.messageKey)
    }
}
