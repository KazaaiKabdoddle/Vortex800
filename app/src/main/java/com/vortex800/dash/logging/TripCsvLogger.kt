package com.vortex800.dash.logging

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** In-memory trip logger. It stores only the CSV export document after Stop and never uses DataStore. */
class TripCsvLogger(
    private val wallClockMillis: () -> Long = System::currentTimeMillis,
    private val elapsedRealtimeMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val pidColumns = linkedSetOf<PidType>()
    private val rows = mutableListOf<TripCsvRow>()
    private val diagnosticFields = linkedMapOf<String, String>().apply { putAll(defaultDiagnosticFields()) }
    private var startedAtEpochMillis: Long = 0L
    private var startedAtElapsedMillis: Long = 0L

    var isRecording: Boolean = false
        private set

    val rowCount: Int get() = rows.size
    val activeColumns: List<PidType> get() = pidColumns.toList()

    fun start(activePids: Collection<PidType>) {
        rows.clear()
        pidColumns.clear()
        pidColumns.addAll(activePids.distinct())
        startedAtEpochMillis = wallClockMillis()
        startedAtElapsedMillis = elapsedRealtimeMillis()
        isRecording = true
    }

    /** Last successful diagnostic scans are copied into subsequent trip rows. */
    fun updateDiagnosticFields(fields: Map<String, String>) {
        if (fields.isEmpty()) return
        diagnosticFields.putAll(fields.mapValues { (_, value) -> value.ifBlank { "No data" } })
    }

    /** Missing, unsupported, stale, or malformed values are explicitly emitted as "No data". */
    fun record(readings: Map<PidType, SensorReading>) {
        if (!isRecording) return
        pidColumns.addAll(readings.keys)
        val nowEpoch = wallClockMillis()
        val elapsedSeconds = ((elapsedRealtimeMillis() - startedAtElapsedMillis).coerceAtLeast(0L)) / 1000.0
        val values = linkedMapOf<PidType, String>()
        val statuses = linkedMapOf<PidType, String>()
        val sources = linkedMapOf<PidType, String>()
        val lastSuccessfulTimes = linkedMapOf<PidType, String>()
        val rawResponses = linkedMapOf<PidType, String>()
        val errorReasons = linkedMapOf<PidType, String>()
        pidColumns.forEach { pid ->
            val reading = readings[pid]
            val value = reading?.value
            values[pid] = if (
                reading?.status == SensorStatus.VALID && value != null && value.isFinite() && reading.source != ReadingSource.NONE
            ) formatNumber(value) else "No data"
            statuses[pid] = reading?.status?.name ?: "NOT_QUERIED"
            sources[pid] = reading?.source?.name ?: ReadingSource.NONE.name
            lastSuccessfulTimes[pid] = reading?.lastSuccessfulTimestampEpochMillis?.let(::isoInstant) ?: "No data"
            rawResponses[pid] = reading?.rawResponse?.trim()?.takeIf(String::isNotEmpty) ?: "No data"
            errorReasons[pid] = reading?.errorMessage?.trim()?.takeIf(String::isNotEmpty) ?: "No data"
        }
        rows += TripCsvRow(
            isoTimestamp = isoInstant(nowEpoch),
            elapsedSeconds = elapsedSeconds,
            values = values,
            statuses = statuses,
            sources = sources,
            lastSuccessfulTimestamps = lastSuccessfulTimes,
            rawResponses = rawResponses,
            errorReasons = errorReasons,
            diagnosticFields = diagnosticFields.toMap(),
        )
    }

    /** Ends recording and returns an export document; caller chooses Save or Share. */
    fun stop(): TripCsvDocument? {
        if (!isRecording) return null
        isRecording = false
        if (rows.isEmpty()) return null
        val filenameTimestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)
            .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(startedAtEpochMillis))
        val columns = pidColumns.toList()
        val document = TripCsvDocument(
            fileName = "Vortex800_Log_$filenameTimestamp.csv",
            csv = TripCsvFormatter.format(columns, rows.toList()),
            rowCount = rows.size,
            pids = columns,
        )
        rows.clear()
        pidColumns.clear()
        return document
    }

    fun cancel() {
        isRecording = false
        rows.clear()
        pidColumns.clear()
    }

    private fun formatNumber(value: Double): String =
        java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun isoInstant(epochMillis: Long): String =
        DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(epochMillis))

    companion object {
        /** Essential values are recorded even if their gauges are not on the selected dashboard. */
        val REQUIRED_TELEMETRY_PIDS = listOf(
            PidType.RPM,
            PidType.SPEED,
            PidType.COOLANT_TEMP,
            PidType.THROTTLE_POSITION,
            PidType.SHORT_TERM_FUEL_TRIM,
            PidType.LONG_TERM_FUEL_TRIM,
            PidType.SHORT_TERM_FUEL_TRIM_BANK_2,
            PidType.LONG_TERM_FUEL_TRIM_BANK_2,
            PidType.MAF,
            PidType.VOLTAGE,
            PidType.TOTAL_MISFIRES,
        )

        private fun defaultDiagnosticFields(): Map<String, String> = buildMap {
            listOf("stored", "pending", "permanent").forEach { category ->
                put("${category}_dtc_status", "NOT_QUERIED")
                put("${category}_dtc_codes", "No data")
                put("${category}_dtc_raw_response", "No data")
                put("${category}_dtc_error", "No data")
                put("${category}_dtc_last_update_iso", "No data")
            }
            put("gm_misfire_scan_status", "NOT_QUERIED")
            put("gm_misfire_scan_last_update_iso", "No data")
            put("gm_total_current_window_status", "NOT_QUERIED")
            put("gm_total_current_window_count", "No data")
            put("gm_total_current_window_did", "1200")
            put("gm_total_current_window_raw", "No data")
            for (cylinder in 1..8) {
                val key = "gm_misfire_cylinder_$cylinder"
                put("${key}_status", "NOT_QUERIED")
                put("${key}_count", "No data")
                put("${key}_did", "No data")
                put("${key}_raw", "No data")
                put("${key}_error", "No data")
            }
        }
    }
}

data class TripCsvRow(
    val isoTimestamp: String,
    val elapsedSeconds: Double,
    val values: Map<PidType, String>,
    val statuses: Map<PidType, String> = emptyMap(),
    val sources: Map<PidType, String> = emptyMap(),
    val lastSuccessfulTimestamps: Map<PidType, String> = emptyMap(),
    val rawResponses: Map<PidType, String> = emptyMap(),
    val errorReasons: Map<PidType, String> = emptyMap(),
    val diagnosticFields: Map<String, String> = emptyMap(),
)

data class TripCsvDocument(
    val fileName: String,
    val csv: String,
    val rowCount: Int,
    val pids: List<PidType>,
)

/** Deterministic formatter; existing timestamp/elapsed/PID columns keep their original order. */
object TripCsvFormatter {
    fun format(pids: List<PidType>, rows: List<TripCsvRow>): String = buildString {
        val columns = pids.distinct()
        val qualityColumns = buildList {
            columns.forEach { pid ->
                add("${pid.name}_Status")
                add("${pid.name}_Source")
                add("${pid.name}_Last_Success_ISO")
                add("${pid.name}_Raw_Response")
                add("${pid.name}_Error")
            }
        }
        val diagnosticColumns = (defaultDiagnosticFieldNames() + rows.flatMap { it.diagnosticFields.keys }).distinct()
        val header = listOf("ISO_Timestamp", "Elapsed_Sec") + columns.map(PidType::name) + qualityColumns + diagnosticColumns
        append(header.joinToString(",") { escape(it) })
        append('\n')
        rows.forEach { row ->
            val fields = buildList {
                add(row.isoTimestamp)
                add(String.format(Locale.US, "%.2f", row.elapsedSeconds.coerceAtLeast(0.0)))
                columns.forEach { pid ->
                    val value = row.values[pid]
                    val status = row.statuses[pid]
                    val source = row.sources[pid]
                    val numericValue = value?.toDoubleOrNull()
                    add(
                        if (status == SensorStatus.VALID.name && source != null && source != ReadingSource.NONE.name &&
                            numericValue != null && numericValue.isFinite()
                        ) value else "No data",
                    )
                }
                columns.forEach { pid ->
                    add(row.statuses[pid] ?: "NOT_QUERIED")
                    add(row.sources[pid] ?: ReadingSource.NONE.name)
                    add(row.lastSuccessfulTimestamps[pid] ?: "No data")
                    add(row.rawResponses[pid] ?: "No data")
                    add(row.errorReasons[pid] ?: "No data")
                }
                diagnosticColumns.forEach { key -> add(row.diagnosticFields[key] ?: if (key.endsWith("_status")) "NOT_QUERIED" else "No data") }
            }
            append(fields.joinToString(",") { escape(it) })
            append('\n')
        }
    }

    private fun defaultDiagnosticFieldNames(): List<String> = buildList {
        listOf("stored", "pending", "permanent").forEach { category ->
            add("${category}_dtc_status")
            add("${category}_dtc_codes")
            add("${category}_dtc_raw_response")
            add("${category}_dtc_error")
            add("${category}_dtc_last_update_iso")
        }
        add("gm_misfire_scan_status")
        add("gm_misfire_scan_last_update_iso")
        add("gm_total_current_window_status")
        add("gm_total_current_window_count")
        add("gm_total_current_window_did")
        add("gm_total_current_window_raw")
        for (cylinder in 1..8) {
            val key = "gm_misfire_cylinder_$cylinder"
            add("${key}_status")
            add("${key}_count")
            add("${key}_did")
            add("${key}_raw")
            add("${key}_error")
        }
    }

    internal fun escape(value: String): String = if (
        value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    ) "\"${value.replace("\"", "\"\"")}\"" else value
}
