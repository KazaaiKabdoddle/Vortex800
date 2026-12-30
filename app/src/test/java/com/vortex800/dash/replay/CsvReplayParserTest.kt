package com.vortex800.dash.replay

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvReplayParserTest {
    @Test fun parsesDiagnosticCsvAndElapsedDeltas() {
        val csv = """ISO_Timestamp,Elapsed_Sec,RPM,SPEED,COOLANT_TEMP,VOLTAGE,SHORT_TERM_FUEL_TRIM,LONG_TERM_FUEL_TRIM,MAF,TOTAL_MISFIRES,BAROMETRIC_PRESSURE,ENGINE_OIL_TEMP,MAP,INTAKE_AIR_TEMP,O2_VOLTAGE_B1S1,O2_VOLTAGE_B2S1,THROTTLE_POSITION,SHORT_TERM_FUEL_TRIM_BANK_2,LONG_TERM_FUEL_TRIM_BANK_2,COMMANDED_EGR,EGR_ERROR,KNOCK_RETARD
2026-12-29T12:00:00Z,0.00,650,0,88,14.2,3.1,7.0,4.2,No data,100,95,35,22,0.45,0.46,12,2.1,4.0,0,-0.5,1.2
2026-12-29T12:00:01Z,1.25,720,8,89,14.1,No data,7.0,5.0,2,100,96,36,23,0.60,0.40,14,2.2,4.1,12,0.2,1.3"""
        val session = CsvReplayEngine.parse(csv)
        assertEquals(2, session.frames.size)
        assertEquals(1.25, session.frames[1].elapsedSec, 0.0001)
        assertEquals(650.0, session.frames[0].readings.getValue(PidType.RPM).value!!, 0.0)
        assertEquals(ReadingSource.REPLAY, session.frames[0].readings.getValue(PidType.RPM).source)
        assertEquals(SensorStatus.VALID, session.frames[0].readings.getValue(PidType.RPM).status)
        assertNull(session.frames[0].readings.getValue(PidType.TOTAL_MISFIRES).value)
        assertEquals(SensorStatus.NO_DATA, session.frames[0].readings.getValue(PidType.TOTAL_MISFIRES).status)
        assertNull(session.frames[1].readings.getValue(PidType.SHORT_TERM_FUEL_TRIM).value)
        assertEquals(12.0, session.frames[1].readings.getValue(PidType.COMMANDED_EGR).value!!, 0.0)
    }

    @Test fun supportsLegacyPidOnlyCsvAndQuotedCells() {
        val csv = "Timestamp,Elapsed_Sec,RPM,COOLANT_TEMP,THROTTLE_POSITION\n2026-12-29T12:00:00Z,0,\"1200\",No data,\"25\"\n2026-12-29T12:00:02Z,2,1400,91,30"
        val session = CsvReplayEngine.parse(csv)
        assertEquals(2, session.frames.size)
        assertEquals(2.0, session.frames[1].elapsedSec, 0.0)
        assertEquals(25.0, session.frames[0].readings.getValue(PidType.THROTTLE_POSITION).value!!, 0.0)
        assertNull(session.frames[0].readings.getValue(PidType.COOLANT_TEMP).value)
        assertEquals(1400.0, session.frames[1].readings.getValue(PidType.RPM).value!!, 0.0)
    }

    @Test fun mapsEveryPidTypeByLegacyEnumHeaderAndKeepsBlankAsNoData() {
        val headers = PidType.values().joinToString(",") { it.name }
        val values = PidType.values().joinToString(",") { if (it == PidType.RPM) "850" else "No data" }
        val session = CsvReplayEngine.parse("Elapsed_Sec,$headers\n0,$values\n1,$values")
        assertEquals(PidType.values().size, session.frames.first().readings.size)
        PidType.values().forEach { pid ->
            assertEquals(ReadingSource.REPLAY, session.frames.first().readings.getValue(pid).source)
            if (pid == PidType.RPM) assertEquals(850.0, session.frames.first().readings.getValue(pid).value!!, 0.0)
            else assertNull(session.frames.first().readings.getValue(pid).value)
        }
        assertTrue(session.totalDurationSec >= 1.0)
    }
}
