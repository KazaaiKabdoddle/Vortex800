package com.vortex800.dash

import com.vortex800.dash.model.PidType
import com.vortex800.dash.obd.GmMisfireCountAggregator
import com.vortex800.dash.obd.GmMode22Dids
import com.vortex800.dash.obd.Mode22ValueDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Mode22GmPidDecoderTest {
    @Test
    fun ignitionOneVoltageUsesTenthsOfAVolt() {
        assertEquals(14.5, Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "62114191")!!, 0.0001)
        assertEquals(12.6, Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "7E8 03 62 11 41 7E")!!, 0.0001)
    }

    @Test
    fun transmissionTemperaturePrioritizesPre2005VpwFormula() {
        // The 2000 Silverado VPW DID 221940 reports degrees Fahrenheit as A - 40.
        assertEquals(60.0, Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x1940, "62194064")!!, 0.0001)
        // Retain the alternate DID's previous Celsius-to-Fahrenheit scale for non-VPW profiles.
        assertEquals(140.0, Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x11BD, "7E8066211BD64")!!, 0.0001)
        assertEquals(listOf(0x1940, 0x11BD), GmMode22Dids.candidatesFor(PidType.TRANS_FLUID_TEMP))
    }

    @Test
    fun engineOilPressureUsesPre2005VpwScaleAndClampsAtZero() {
        assertEquals(47.5, Mode22ValueDecoder.decode(PidType.ENGINE_OIL_PRESSURE, 0x115C, "62115C64")!!, 0.0001)
        assertEquals(0.0, Mode22ValueDecoder.decode(PidType.ENGINE_OIL_PRESSURE, 0x115C, "62115C10")!!, 0.0001)
        assertEquals(listOf(0x115C, 0x1470), GmMode22Dids.candidatesFor(PidType.ENGINE_OIL_PRESSURE))
    }

    @Test
    fun knockRetardUsesVpwScaleThenAlternateFallbackScale() {
        assertEquals(0.87890625, Mode22ValueDecoder.decode(PidType.KNOCK_RETARD, 0x11A6, "7E8066211A60A")!!, 0.0001)
        assertEquals(1.0, Mode22ValueDecoder.decode(PidType.KNOCK_RETARD, 0x125D, "62125D10")!!, 0.0001)
        assertEquals(listOf(0x11A6, 0x125D), GmMode22Dids.candidatesFor(PidType.KNOCK_RETARD))
    }

    @Test
    fun totalMisfiresUsesPrimaryDidAndCylinderCurrentCounters() {
        assertEquals(listOf(0x1200), GmMode22Dids.candidatesFor(PidType.TOTAL_MISFIRES))
        assertEquals(5.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "62120005")!!, 0.0)
        val dids = GmMode22Dids.currentMisfireCylinderDids
        assertEquals(listOf(0x1205, 0x1206, 0x1207, 0x1208, 0x11EA, 0x11EB, 0x11EC, 0x11ED), dids)
        val counts = dids.mapIndexed { index, did ->
            Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, did, "62${did.toString(16).uppercase().padStart(4, '0')}${(index + 1).toString(16).padStart(2, '0')}")
        }
        assertEquals(36.0, GmMisfireCountAggregator.sumCylinderCounts(counts)!!, 0.0)
        assertNull(GmMisfireCountAggregator.sumCylinderCounts(counts.dropLast(1)))
        assertNull(GmMisfireCountAggregator.sumCylinderCounts(counts.dropLast(1) + null))
    }

    @Test
    fun totalMisfiresRetainsLegacyWordPayloadCompatibilityAndZeroIsValid() {
        assertEquals(255.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1206, "621206FF")!!, 0.0)
        assertEquals(256.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1206, "6212060100")!!, 0.0)
        assertEquals(17.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x11EA, "6211EA0011")!!, 0.0)
        assertEquals(0.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "00")!!, 0.0)
        assertEquals(0.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "0000")!!, 0.0)
        assertEquals(17.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x11EA, "0011")!!, 0.0)
    }

    @Test
    fun negativeResponsesAndMalformedPayloadsAreRejected() {
        assertNull(Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x1940, "NO DATA"))
        assertNull(Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x1940, "6211BD64"))
        assertNull(Mode22ValueDecoder.decode(PidType.ENGINE_OIL_PRESSURE, 0x115C, "62115CXX"))
        assertNull(Mode22ValueDecoder.decode(PidType.RPM, 0x115C, "62115C64"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "7F 22 12"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "7F 22 31"))
        assertNull(Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "NO DATA"))
    }
}
