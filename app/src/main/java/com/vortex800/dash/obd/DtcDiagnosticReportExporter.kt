package com.vortex800.dash.obd

import com.vortex800.dash.repository.PcmInfoSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formats the last DTC Diagnostics screen snapshot without issuing any OBD requests. */
object DtcDiagnosticReportExporter {
    const val DEFAULT_VEHICLE_TARGET = "2000 Chevrolet Silverado 1500 · 5.3L V8 · SAE J1850 VPW"

    private val isoFormatter: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT
    private val filenameFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US).withZone(ZoneId.systemDefault())

    fun defaultFileName(timestampEpochMillis: Long): String {
        val localTimestamp = filenameFormatter.format(Instant.ofEpochMilli(timestampEpochMillis))
        return "Vortex800_DTC_Report_${localTimestamp}.txt"
    }

    fun createReport(
        timestampEpochMillis: Long,
        connectionTransportStatus: String,
        dtcResults: List<DtcQueryResult>,
        gmMisfireReport: GmMisfireReport? = null,
        gmMisfireScanAttempted: Boolean = false,
        gmMisfireScanTimestampEpochMillis: Long? = null,
        gmMisfireScanError: String? = null,
        gmMisfireScanInProgress: Boolean = false,
        freezeFrame: List<FreezeFrameValue> = emptyList(),
        pcmInfo: PcmInfoSnapshot? = null,
        vehicleTarget: String = DEFAULT_VEHICLE_TARGET,
    ): String = buildString {
        appendLine("Vortex800 DTC Diagnostics Report")
        appendLine("================================")
        append("Timestamp: ").append(isoFormatter.format(Instant.ofEpochMilli(timestampEpochMillis))).append('\n')
        appendLine("Vehicle target: $vehicleTarget")
        appendLine("Connection transport status: ${connectionTransportStatus.ifBlank { "Unknown" }}")
        appendLine()
        appendLine("DTC SCAN RESULTS")
        appendLine("----------------")

        val resultsByCategory = dtcResults.associateBy { it.category }
        DtcCategory.values().forEach { category ->
            val result = resultsByCategory[category]
            appendLine()
            appendLine("${category.displayName}")
            if (result == null) {
                appendLine("Query status: ERROR")
                appendLine("Source status: MISSING_RESULT")
                appendLine("Codes: No result captured for this category.")
                appendLine("Raw adapter reply: No data captured.")
                appendLine("Error: The DTC scan snapshot did not contain this category.")
            } else {
                val reportStatus = when (result.status) {
                    DtcQueryStatus.SUCCESS -> if (result.codes.isEmpty()) "EMPTY" else "VALID"
                    DtcQueryStatus.UNSUPPORTED -> "UNSUPPORTED"
                    DtcQueryStatus.NO_DATA, DtcQueryStatus.ERROR, DtcQueryStatus.NOT_QUERIED -> "ERROR"
                }
                appendLine("Query status: $reportStatus")
                appendLine("Source parser status: ${result.status.name}")
                if (result.codes.isEmpty()) {
                    appendLine(
                        if (reportStatus == "EMPTY") "Codes: No DTCs reported by the positive PCM response."
                        else "Codes: No codes decoded; this query was not a confirmed empty result."
                    )
                } else {
                    appendLine("Codes:")
                    result.codes.forEach { code ->
                        appendLine("  ID: ${code.code}")
                        appendLine("  Description: ${code.description}")
                        appendLine("  Query status: $reportStatus")
                    }
                }
                appendLine("Raw adapter reply (exact captured text):")
                appendLine(result.rawResponse?.takeIf { it.isNotBlank() } ?: "No data captured.")
                if (!result.error.isNullOrBlank()) appendLine("Error detail: ${result.error}")
                append("Query timestamp: ").append(isoFormatter.format(Instant.ofEpochMilli(result.timestampEpochMillis))).append('\n')
            }
        }

        appendLine()
        appendLine("GM P01 MODE 22 MISFIRE SCAN")
        appendLine("---------------------------")
        when {
            gmMisfireReport != null -> {
                appendLine("Scan status: ${gmMisfireReport.overallStatus.name}")
                append("Scan timestamp: ").append(isoFormatter.format(Instant.ofEpochMilli(gmMisfireReport.timestampEpochMillis))).append('\n')
                if (gmMisfireScanInProgress) appendLine("Note: A newer manual scan was in progress; values below are the last completed scan.")
                appendCounter(gmMisfireReport.total)
                gmMisfireReport.cylinders.forEach { appendCounter(it) }
                appendLine("Mode 06: Not decoded; no verified P01 test-ID mapping is configured.")
            }
            !gmMisfireScanAttempted -> appendLine("Not run")
            gmMisfireScanInProgress -> {
                appendLine("Scan status: IN_PROGRESS")
                gmMisfireScanTimestampEpochMillis?.let {
                    append("Scan started: ").append(isoFormatter.format(Instant.ofEpochMilli(it))).append('\n')
                }
                appendLine("No completed GM misfire result is available yet.")
            }
            else -> {
                appendLine("Scan status: ERROR")
                gmMisfireScanTimestampEpochMillis?.let {
                    append("Scan attempted: ").append(isoFormatter.format(Instant.ofEpochMilli(it))).append('\n')
                }
                appendLine("Error: ${gmMisfireScanError?.takeIf(String::isNotBlank) ?: "No GM misfire result was captured."}")
            }
        }

        appendLine()
        appendLine("MODE 02 FREEZE FRAME SNAPSHOT")
        appendLine("-----------------------------")
        if (freezeFrame.isEmpty()) appendLine("Not queried") else freezeFrame.forEach { item ->
            appendLine("${item.label}: ${if (item.valid) item.value else "No data"}")
            appendLine("  Raw response: ${item.rawResponse.ifBlank { "No data" }}")
        }
        appendLine()
        appendLine("PCM INFO & READINESS")
        appendLine("--------------------")
        if (pcmInfo == null) appendLine("Not queried") else {
            appendLine("VIN: ${pcmInfo.vin ?: "No data"}")
            appendLine("Readiness raw response: ${pcmInfo.readinessRaw.ifBlank { "No data" }}")
            appendLine("VIN raw response: ${pcmInfo.vinRaw.ifBlank { "No data" }}")
            pcmInfo.readiness?.let { readiness ->
                appendLine("MIL lamp: ${if (readiness.milOn) "ON" else "OFF"}")
                appendLine("Stored DTC count: ${readiness.storedDtcCount}")
                readiness.monitors.forEach { monitor ->
                    appendLine("${monitor.name}: ${if (!monitor.supported) "Not supported" else if (monitor.complete == true) "Complete" else "Incomplete"}")
                }
            } ?: appendLine("Readiness decode: No data / unsupported response")
        }

        appendLine()
        appendLine("Interpretation notes")
        appendLine("--------------------")
        appendLine("EMPTY means a positive DTC-service response contained no codes. NO_DATA is not treated as EMPTY.")
        appendLine("A reachable TCP port or accepted adapter command does not by itself prove PCM support.")
        appendLine("GM-enhanced data is a manual Mode 22 snapshot; unsupported or missing values are not converted to zero.")
    }

    private fun StringBuilder.appendCounter(reading: EnhancedCounterReading) {
        appendLine()
        appendLine("${reading.label} · DID 0x${GmMisfireReport.didHex(reading.did)}")
        appendLine("Status: ${reading.status.name}")
        appendLine("Value: ${reading.value?.takeIf { reading.status == EnhancedDataStatus.VALID }?.toString() ?: "No data"}")
        appendLine("Raw adapter reply (exact captured text):")
        appendLine(reading.rawResponse?.takeIf { it.isNotBlank() } ?: "No data captured.")
        if (!reading.error.isNullOrBlank()) appendLine("Error detail: ${reading.error}")
        append("Reading timestamp: ").append(isoFormatter.format(Instant.ofEpochMilli(reading.timestampEpochMillis))).append('\n')
    }
}
