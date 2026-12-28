package com.vortex800.dash.logging

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** In-memory CSV trip logger. It intentionally does not depend on DataStore or persist during recording. */
class TripCsvLogger(
    private val wallClockMillis: () -> Long = System::currentTimeMillis,
    private val elapsedRealtimeMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val pidColumns = linkedSetOf<PidType>()
    private val rows = mutableListOf<TripCsvRow>()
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

    /** Called only by the dashboard sampler; missing/invalid sensor values produce empty CSV cells. */
    fun record(readings: Map<PidType, SensorReading>) {
        if (!isRecording) return
        pidColumns.addAll(readings.keys)
        val nowEpoch = wallClockMillis()
        val elapsedSeconds = ((elapsedRealtimeMillis() - startedAtElapsedMillis).coerceAtLeast(0L)) / 1000.0
        val values = readings.mapNotNull { (pid, reading) ->
            val value = reading.value
            if (reading.status == SensorStatus.VALID && value != null && value.isFinite()) {
                pid to formatNumber(value)
            } else null
        }.toMap()
        rows += TripCsvRow(
            isoTimestamp = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(nowEpoch)),
            elapsedSeconds = elapsedSeconds,
            values = values,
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
        // Keep only the export document after Stop; discard duplicate raw row objects to limit memory.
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
}

data class TripCsvRow(
    val isoTimestamp: String,
    val elapsedSeconds: Double,
    val values: Map<PidType, String>,
)

data class TripCsvDocument(
    val fileName: String,
    val csv: String,
    val rowCount: Int,
    val pids: List<PidType>,
)

/** Deterministic formatter separated from Android file pickers to allow JVM unit tests. */
object TripCsvFormatter {
    fun format(pids: List<PidType>, rows: List<TripCsvRow>): String = buildString {
        val columns = pids.distinct()
        append((listOf("ISO_Timestamp", "Elapsed_Sec") + columns.map(PidType::name)).joinToString(",") { escape(it) })
        append('\n')
        rows.forEach { row ->
            val fields = buildList {
                add(row.isoTimestamp)
                add(String.format(Locale.US, "%.2f", row.elapsedSeconds.coerceAtLeast(0.0)))
                columns.forEach { pid -> add(row.values[pid].orEmpty()) }
            }
            append(fields.joinToString(",") { escape(it) })
            append('\n')
        }
    }

    internal fun escape(value: String): String = if (
        value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    ) "\"${value.replace("\"", "\"\"")}\"" else value
}
