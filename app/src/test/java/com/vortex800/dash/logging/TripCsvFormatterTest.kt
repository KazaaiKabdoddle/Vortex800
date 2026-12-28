package com.vortex800.dash.logging

import com.vortex800.dash.model.PidType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripCsvFormatterTest {
    @Test
    fun exportsTimestampElapsedAndOnlyRequestedPidColumns() {
        val csv = TripCsvFormatter.format(
            pids = listOf(PidType.RPM, PidType.TRANS_FLUID_TEMP),
            rows = listOf(
                TripCsvRow(
                    isoTimestamp = "2026-12-24T12:00:00Z",
                    elapsedSeconds = 1.25,
                    values = mapOf(PidType.RPM to "650", PidType.TRANS_FLUID_TEMP to "194.2"),
                ),
            ),
        )
        assertEquals(
            "ISO_Timestamp,Elapsed_Sec,RPM,TRANS_FLUID_TEMP\n" +
                "2026-12-24T12:00:00Z,1.25,650,194.2\n",
            csv,
        )
    }

    @Test
    fun missingSensorValueRemainsBlankAndCommaOrQuoteIsEscaped() {
        val csv = TripCsvFormatter.format(
            pids = listOf(PidType.RPM),
            rows = listOf(TripCsvRow("note, \"sample\"", 0.0, emptyMap())),
        )
        assertTrue(csv.contains("\"note, \"\"sample\"\"\",0.00,\n"))
    }

    @Test
    fun loggerKeepsRecordingInMemoryAndCreatesTimestampedCsvDocument() {
        var epoch = 1_798_128_000_000L
        var elapsed = 1000L
        val logger = TripCsvLogger(wallClockMillis = { epoch }, elapsedRealtimeMillis = { elapsed })
        logger.start(listOf(PidType.RPM))
        elapsed += 1500L
        epoch += 1500L
        logger.record(mapOf(PidType.RPM to com.vortex800.dash.model.SensorReading(
            value = 750.0,
            unit = "rpm",
            source = com.vortex800.dash.model.ReadingSource.SIMULATOR,
            status = com.vortex800.dash.model.SensorStatus.VALID,
        )))
        val document = logger.stop()!!
        assertTrue(document.fileName.startsWith("Vortex800_Log_"))
        assertTrue(document.fileName.endsWith(".csv"))
        assertEquals(1, document.rowCount)
        assertTrue(document.csv.contains("RPM\n"))
        assertTrue(document.csv.contains(",1.50,750\n"))
        assertTrue(!logger.isRecording)
    }
}
