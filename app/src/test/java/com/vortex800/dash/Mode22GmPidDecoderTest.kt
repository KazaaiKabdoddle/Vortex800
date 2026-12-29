package com.vortex800.dash

import com.vortex800.dash.model.PidType
import com.vortex800.dash.obd.EnhancedCounterReading
import com.vortex800.dash.obd.EnhancedDataStatus
import com.vortex800.dash.obd.GmMisfireReport
import com.vortex800.dash.obd.GmMode22Dids
import com.vortex800.dash.obd.Mode22ValueDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** These are response-parser fixtures only; none is presented as a live P01 capture. */
class Mode22GmPidDecoderTest {
    @Test
    fun ignitionVoltageRequiresExactDIDAndOneDataByte() {
        assertEquals(14.5, Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "62114191")!!, 0.0001)
        assertEquals(14.5, Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "6C F1 10 62 11 41 91")!!, 0.0001)
        assertNull(Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "7E8 03 62 11 41 91"))
        assertNull(Mode22ValueDecoder.decode(PidType.VOLTAGE, 0x1141, "6C F0 10 62 11 41 91"))
    }

    @Test
    fun unverifiedTransmissionTemperatureAndOilPressureAreNotSentOrConverted() {
        // The supplied GM table identifies 0x11BD as an EGR trip-sample count and 0x115C as
        // a pressure-sensor voltage without a verified target-OSID PSI scale. 0x1940 lacks a
        // trustworthy matching definition in the files inspected. These fixtures must not become gauges.
        assertEquals(emptyList<Int>(), GmMode22Dids.candidatesFor(PidType.TRANS_FLUID_TEMP))
        assertEquals(emptyList<Int>(), GmMode22Dids.candidatesFor(PidType.ENGINE_OIL_PRESSURE))
        assertNull(Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x1940, "62194064"))
        assertNull(Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x11BD, "6211BD64"))
        assertNull(Mode22ValueDecoder.decode(PidType.ENGINE_OIL_PRESSURE, 0x115C, "62115C64"))
    }

    @Test
    fun knockRetardUsesTheDefinedP01ScaleWithoutUnverifiedFallback() {
        assertEquals(0.87890625, Mode22ValueDecoder.decode(PidType.KNOCK_RETARD, 0x11A6, "6211A60A")!!, 0.0001)
        assertEquals(listOf(0x11A6), GmMode22Dids.candidatesFor(PidType.KNOCK_RETARD))
        assertNull(Mode22ValueDecoder.decode(PidType.KNOCK_RETARD, 0x125D, "62125D10"))
    }

    @Test
    fun primaryCurrentWindowMisfireCounterAndCylinderMappingAreExplicit() {
        assertEquals(listOf(0x1200), GmMode22Dids.candidatesFor(PidType.TOTAL_MISFIRES))
        assertEquals(5.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "62120005")!!, 0.0)
        assertEquals(0.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "62120000")!!, 0.0)
        assertEquals(
            listOf(0x1206, 0x1205, 0x1207, 0x1208, 0x11EA, 0x11EB, 0x11EC, 0x11ED),
            GmMode22Dids.currentMisfireCylinderDids,
        )
        GmMode22Dids.currentMisfireCylinderDids.forEach { did ->
            assertEquals(1.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, did, "62${did.toString(16).uppercase().padStart(4, '0')}01")!!, 0.0)
        }
    }

    @Test
    fun misfireCsvNeverPublishesCounterWhenStatusIsNotValid() {
        val report = GmMisfireReport(
            overallStatus = EnhancedDataStatus.NO_DATA,
            total = EnhancedCounterReading(
                label = "Total current-window misfires",
                did = 0x1200,
                status = EnhancedDataStatus.NO_DATA,
                value = 7, // deliberately inconsistent fixture to exercise the export guard
                rawResponse = "NO DATA",
            ),
            cylinders = listOf(
                EnhancedCounterReading("Cylinder 1", 0x1206, EnhancedDataStatus.ERROR, value = 3, error = "Malformed reply"),
            ),
        )
        val fields = report.toCsvFields()
        assertEquals("No data", fields["gm_total_current_window_count"])
        assertEquals("No data", fields["gm_misfire_cylinder_1_count"])
        assertEquals("NO_DATA", fields["gm_total_current_window_status"])
    }

    @Test
    fun rejectsUnassociatedMalformedTruncatedDuplicateAndNegativeResponses() {
        assertNull(Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x1940, "NO DATA"))
        assertNull(Mode22ValueDecoder.decode(PidType.TRANS_FLUID_TEMP, 0x1940, "6211BD64"))
        assertNull(Mode22ValueDecoder.decode(PidType.ENGINE_OIL_PRESSURE, 0x115C, "62115CXX"))
        assertNull(Mode22ValueDecoder.decode(PidType.ENGINE_OIL_PRESSURE, 0x115C, "62115C"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "6212000500"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "7F 22 12"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "62120005\n62120006"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "0005"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "NO DATA\n62120005"))
        assertNull(Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, 0x1200, "62120005\n62120105"))
    }
}
