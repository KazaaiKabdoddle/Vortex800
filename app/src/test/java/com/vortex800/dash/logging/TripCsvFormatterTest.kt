package com.vortex800.dash.logging

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripCsvFormatterTest {
    @Test
    fun preservesExistingLeadingColumnsAndAddsQualityDiagnosticColumns() {
        val csv = TripCsvFormatter.format(
            pids = listOf(PidType.RPM, PidType.TRANS_FLUID_TEMP),
            rows = listOf(
                TripCsvRow(
                    isoTimestamp = "2026-12-24T12:00:00Z",
                    elapsedSeconds = 1.25,
                    values = mapOf(PidType.RPM to "650", PidType.TRANS_FLUID_TEMP to "No data"),
                    statuses = mapOf(PidType.RPM to "VALID", PidType.TRANS_FLUID_TEMP to "UNSUPPORTED"),
                    sources = mapOf(PidType.RPM to "VEHICLE", PidType.TRANS_FLUID_TEMP to "VEHICLE"),
                    lastSuccessfulTimestamps = mapOf(PidType.RPM to "2026-12-24T12:00:00Z"),
                    rawResponses = mapOf(PidType.RPM to "41 0C 0A 28"),
                    errorReasons = mapOf(PidType.TRANS_FLUID_TEMP to "No verified DID or scale"),
                ),
            ),
        )
        val header = csv.lineSequence().first()
        assertTrue(header.startsWith("ISO_Timestamp,Elapsed_Sec,RPM,TRANS_FLUID_TEMP,RPM_Status,RPM_Source"))
        assertTrue(header.contains("RPM_Raw_Response"))
        assertTrue(header.contains("RPM_Error"))
        assertTrue(header.contains("TRANS_FLUID_TEMP_Status"))
        assertTrue(header.contains("stored_dtc_status"))
        assertTrue(header.contains("gm_misfire_cylinder_8_count"))
        val row = csv.lineSequence().drop(1).first()
        assertTrue(row.startsWith("2026-12-24T12:00:00Z,1.25,650,No data,VALID,VEHICLE,"))
        assertTrue(row.contains(",UNSUPPORTED,VEHICLE,"))
        assertTrue(row.contains("41 0C 0A 28"))
        assertTrue(row.contains("No verified DID or scale"))
        assertTrue(row.contains("NOT_QUERIED"))
    }

    @Test
    fun missingOrInvalidReadingsExportNoDataAndEscapeCommaOrQuote() {
        val csv = TripCsvFormatter.format(
            pids = listOf(PidType.RPM),
            rows = listOf(TripCsvRow("note, \"sample\"", 0.0, emptyMap())),
        )
        assertTrue(csv.contains("\"note, \"\"sample\"\"\",0.00,No data"))
        assertTrue(csv.contains("NOT_QUERIED,NONE,No data,No data,No data"))
    }

    @Test
    fun formatterNeverExportsNumericValueWhenStatusIsNotValid() {
        val csv = TripCsvFormatter.format(
            pids = listOf(PidType.RPM),
            rows = listOf(
                TripCsvRow(
                    isoTimestamp = "2026-12-27T12:00:00Z",
                    elapsedSeconds = 0.5,
                    values = mapOf(PidType.RPM to "1800"),
                    statuses = mapOf(PidType.RPM to "NO_DATA"),
                    sources = mapOf(PidType.RPM to "VEHICLE"),
                ),
            ),
        )
        assertTrue(csv.lineSequence().drop(1).first().startsWith("2026-12-27T12:00:00Z,0.50,No data,NO_DATA,VEHICLE"))
    }

    @Test
    fun loggerKeepsRecordingInMemoryAndCreatesTimestampedCsvDocument() {
        var epoch = 1_798_128_000_000L
        var elapsed = 1000L
        val logger = TripCsvLogger(wallClockMillis = { epoch }, elapsedRealtimeMillis = { elapsed })
        logger.start(listOf(PidType.RPM))
        elapsed += 1500L
        epoch += 1500L
        logger.record(mapOf(PidType.RPM to SensorReading(
            value = 750.0,
            unit = "rpm",
            source = ReadingSource.SIMULATOR,
            status = SensorStatus.VALID,
        )))
        val document = logger.stop()!!
        assertTrue(document.fileName.startsWith("Vortex800_Log_"))
        assertTrue(document.fileName.endsWith(".csv"))
        assertEquals(1, document.rowCount)
        assertTrue(document.csv.contains("ISO_Timestamp,Elapsed_Sec,RPM"))
        assertTrue(document.csv.contains(",1.50,750,VALID,SIMULATOR"))
        assertTrue(document.csv.contains("No data"))
        assertTrue(!logger.isRecording)
    }

    @Test
    fun requiredPidsIncludeTpsBothFuelTrimBanksMafAndMisfireCounter() {
        assertTrue(TripCsvLogger.REQUIRED_TELEMETRY_PIDS.containsAll(listOf(
            PidType.RPM, PidType.THROTTLE_POSITION, PidType.SHORT_TERM_FUEL_TRIM,
            PidType.LONG_TERM_FUEL_TRIM, PidType.SHORT_TERM_FUEL_TRIM_BANK_2,
            PidType.LONG_TERM_FUEL_TRIM_BANK_2, PidType.MAF, PidType.TOTAL_MISFIRES,
        )))
    }
}
