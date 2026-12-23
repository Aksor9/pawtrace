package org.pawtrace.core.domain.position

import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.PrivacyTruncation
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PositionUncertaintyTest {
    private val global = AppSettings.DEFAULT

    private fun uncertainty(
        pdop: Double?,
        precisionBits: Int?,
        settings: AppSettings = global,
    ) = PositionUncertainty.of(Samples.fix(minute = 0).copy(pdop = pdop, precisionBits = precisionBits), settings)

    @Test
    fun `with DOP the radius is that of the GPS`() {
        assertEquals(PositionUncertainty.Known(9.0), uncertainty(pdop = 1.8, precisionBits = 32))
        assertEquals(PositionUncertainty.Known(9.0), uncertainty(pdop = 1.8, precisionBits = null))
    }

    @Test
    fun `the base error is a setting`() {
        val pessimistic = assertNotNull(global.with(Defaults.POS_UERE_M, 10).getOrNull())
        assertEquals(PositionUncertainty.Known(18.0), uncertainty(pdop = 1.8, precisionBits = 32, pessimistic))
    }

    @Test
    fun `truncation adds its own radius`() {
        val truncationM = PrivacyTruncation.radiusM(Samples.PLACE, 16)
        assertEquals(PositionUncertainty.Known(9.0 + truncationM), uncertainty(pdop = 1.8, precisionBits = 16))
    }

    @Test
    fun `without DOP the accuracy is unknown, whatever the precision bits`() {
        assertEquals(PositionUncertainty.Unknown(), uncertainty(pdop = null, precisionBits = null))
        assertEquals(PositionUncertainty.Unknown(), uncertainty(pdop = null, precisionBits = 32))
        val truncationM = PrivacyTruncation.radiusM(Samples.PLACE, 16)
        assertEquals(PositionUncertainty.Unknown(truncationM), uncertainty(pdop = null, precisionBits = 16))
    }
}
