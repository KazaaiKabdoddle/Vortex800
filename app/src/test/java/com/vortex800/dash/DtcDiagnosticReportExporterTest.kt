package com.vortex800.dash

import com.vortex800.dash.obd.DiagnosticTroubleCode
import com.vortex800.dash.obd.DtcCategory
import com.vortex800.dash.obd.DtcDiagnosticReportExporter
import com.vortex800.dash.obd.DtcQueryResult
import com.vortex800.dash.obd.DtcQueryStatus
import com.vortex800.dash.obd.EnhancedCounterReading
import com.vortex800.dash.obd.EnhancedDataStatus
import com.vortex800.dash.obd.GmMisfireReport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DtcDiagnosticReportExporterTest {
    @Test
    fun reportIncludesVehicleTimestampTransportAndAllDtcServices() {
        val report = DtcDiagnosticReportExporter.createReport(
            timestampEpochMillis = 1_767_000_000_000L,
            connectionTransportStatus = "Connected — Wi-Fi TCP; SAE J1850 VPW / GM Class 2",
            dtcResults = listOf(
                DtcQueryResult(DtcCategory.STORED, DtcQueryStatus.SUCCESS, listOf(DiagnosticTroubleCode("P0300", "Random/Multiple Cylinder Misfire Detected")), "43 03 00", timestampEpochMillis = 1_767_000_000_001L),
                DtcQueryResult(DtcCategory.PENDING, DtcQueryStatus.SUCCESS, rawResponse = "47 00"),
                DtcQueryResult(DtcCategory.PERMANENT, DtcQueryStatus.UNSUPPORTED, rawResponse = "7F 0A 11"),
            ),
        )

        assertTrue(report.contains("Vehicle target: ${DtcDiagnosticReportExporter.DEFAULT_VEHICLE_TARGET}"))
        assertTrue(report.contains("Connection transport status: Connected"))
        assertTrue(report.contains("Stored / confirmed (Mode 03)"))
        assertTrue(report.contains("Pending (Mode 07)"))
        assertTrue(report.contains("Permanent (Mode 0A)"))
        assertTrue(report.contains("ID: P0300"))
        assertTrue(report.contains("Raw adapter reply (exact captured text):\n43 03 00"))
        assertTrue(report.contains("Query status: VALID"))
        assertTrue(report.contains("Query status: EMPTY"))
        assertTrue(report.contains("Query status: UNSUPPORTED"))
    }

    @Test
    fun noDataIsNotReportedAsAnEmptyDtcList() {
        val report = DtcDiagnosticReportExporter.createReport(
            timestampEpochMillis = 1000L,
            connectionTransportStatus = "Disconnected",
            dtcResults = listOf(DtcQueryResult(DtcCategory.STORED, DtcQueryStatus.NO_DATA, rawResponse = "NO DATA")),
        )

        assertTrue(report.contains("Query status: ERROR"))
        assertTrue(report.contains("Source parser status: NO_DATA"))
        assertTrue(report.contains("NO_DATA is not treated as EMPTY"))
        assertFalse(report.contains("Query status: EMPTY\nSource parser status: NO_DATA"))
    }

    @Test
    fun reportSaysNotRunWhenManualMisfireScanWasNotQueried() {
        val report = DtcDiagnosticReportExporter.createReport(
            timestampEpochMillis = 1000L,
            connectionTransportStatus = "Connected",
            dtcResults = emptyList(),
        )
        assertTrue(report.contains("GM P01 MODE 22 MISFIRE SCAN\n---------------------------\nNot run"))
    }

    @Test
    fun reportIncludesManualMisfireRawRepliesAndNeverTurnsMissingValueIntoZero() {
        val report = DtcDiagnosticReportExporter.createReport(
            timestampEpochMillis = 1000L,
            connectionTransportStatus = "Connected",
            dtcResults = emptyList(),
            gmMisfireReport = GmMisfireReport(
                overallStatus = EnhancedDataStatus.NO_DATA,
                total = EnhancedCounterReading("Current-window total", 0x1200, EnhancedDataStatus.NO_DATA, rawResponse = "NO DATA"),
                cylinders = listOf(EnhancedCounterReading("Cylinder 1", 0x1206, EnhancedDataStatus.VALID, value = 7, rawResponse = "62 12 06 07")),
                timestampEpochMillis = 2000L,
            ),
        )

        assertTrue(report.contains("Current-window total · DID 0x1200"))
        assertTrue(report.contains("Raw adapter reply (exact captured text):\nNO DATA"))
        assertTrue(report.contains("Cylinder 1 · DID 0x1206"))
        assertTrue(report.contains("Value: 7"))
        assertFalse(report.contains("Value: 0"))
    }

    @Test
    fun defaultFilenameUsesRequestedPattern() {
        assertTrue(DtcDiagnosticReportExporter.defaultFileName(1_767_000_000_000L).matches(Regex("Vortex800_DTC_Report_\\d{8}_\\d{4}\\.txt")))
    }
}
