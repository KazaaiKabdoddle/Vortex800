package com.vortex800.dash.replay

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Locale

/** A parsed row in a saved Vortex800 trip log. Missing measurements remain explicitly unavailable. */
data class CsvReplayFrame(
    val elapsedSec: Double,
    val timestampEpochMillis: Long,
    val readings: Map<PidType, SensorReading>,
)

data class CsvReplaySession(val frames: List<CsvReplayFrame>) {
    val totalDurationSec: Double get() = frames.lastOrNull()?.elapsedSec ?: 0.0
}

/** CSV reader for both current diagnostic exports and older PID-only Vortex800 logs. */
object CsvReplayEngine {
    fun parse(csv: String, wallClockMillis: Long = System.currentTimeMillis()): CsvReplaySession {
        val rows = csv.lineSequence().filter { it.isNotBlank() }.map(::splitCsvRow).toList()
        require(rows.size >= 2) { "CSV must contain a header and at least one data row." }
        val header = rows.first().map { it.trim().removePrefix("\uFEFF") }
        val normalized = header.map(::normalizeHeader)
        val elapsedColumn = normalized.indexOfFirst { it in setOf("elapsedsec", "elapsedseconds", "elapsedtime", "elapsed") }
        val isoColumn = normalized.indexOfFirst { it in setOf("isotimestamp", "timestamp", "time", "datetime", "isotime") }
        val pidColumns = linkedMapOf<PidType, Int>()
        normalized.forEachIndexed { index, name ->
            val pid = HEADER_TO_PID[name] ?: runCatching { PidType.valueOf(name.uppercase(Locale.US)) }.getOrNull()
            if (pid != null && pid !in pidColumns) pidColumns[pid] = index
        }
        require(pidColumns.isNotEmpty()) { "No supported Vortex800 telemetry columns were found in this CSV." }

        var previousElapsed = 0.0
        var frameOrdinal = 0
        var baseEpoch = wallClockMillis
        var baseEpochSet = false
        val frames = rows.drop(1).mapNotNull { cells ->
            if (cells.all(String::isBlank)) return@mapNotNull null
            val parsedElapsed = elapsedColumn.takeIf { it >= 0 }?.let { cells.getOrNull(it)?.trim()?.toDoubleOrNull() }
                ?.takeIf { it.isFinite() && it >= 0.0 }
            val isoEpoch = isoColumn.takeIf { it >= 0 }?.let { cells.getOrNull(it)?.trim() }?.let(::parseIsoEpoch)
            if (!baseEpochSet) {
                baseEpoch = if (isoEpoch != null && parsedElapsed != null) isoEpoch - (parsedElapsed * 1000.0).toLong() else isoEpoch ?: wallClockMillis
                baseEpochSet = true
            }
            val elapsed = when {
                parsedElapsed != null -> parsedElapsed
                isoEpoch != null -> ((isoEpoch - baseEpoch).coerceAtLeast(0L) / 1000.0)
                frameOrdinal == 0 -> 0.0
                else -> previousElapsed + 1.0
            }.coerceAtLeast(previousElapsed)
            frameOrdinal++
            previousElapsed = elapsed
            val timestamp = baseEpoch + (elapsed * 1000.0).toLong()
            val readings = PidType.values().associateWith { pid ->
                val raw = pidColumns[pid]?.let { cells.getOrNull(it)?.trim() }
                val value = raw?.takeIf { it.isNotEmpty() && !it.equals("No data", true) && !it.equals("N/A", true) }
                    ?.replace("\"", "")?.toDoubleOrNull()?.takeIf(Double::isFinite)
                if (value == null) SensorReading(
                    value = null, unit = pid.unit, timestampEpochMillis = timestamp,
                    source = ReadingSource.REPLAY, status = SensorStatus.NO_DATA,
                    lastSuccessfulTimestampEpochMillis = null,
                    errorMessage = if (raw.isNullOrBlank() || raw.equals("No data", true)) "No data in saved CSV frame." else "CSV cell is not a valid finite number.",
                ) else SensorReading(
                    value = value, unit = pid.unit, timestampEpochMillis = timestamp,
                    source = ReadingSource.REPLAY, status = SensorStatus.VALID,
                    lastSuccessfulTimestampEpochMillis = timestamp,
                )
            }
            CsvReplayFrame(elapsed, timestamp, readings)
        }
        require(frames.isNotEmpty()) { "CSV contains no replayable data rows." }
        return CsvReplaySession(frames)
    }

    /** Handles commas and escaped quotes inside quoted CSV fields. */
    internal fun splitCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> { field.append('"'); index++ }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> { result += field.toString(); field.setLength(0) }
                else -> field.append(char)
            }
            index++
        }
        result += field.toString()
        return result
    }

    private fun normalizeHeader(value: String): String = value.trim().trim('"').lowercase(Locale.US).filter(Char::isLetterOrDigit)
    private fun parseIsoEpoch(value: String): Long? = try { Instant.parse(value).toEpochMilli() } catch (_: DateTimeParseException) { null }

    private val HEADER_TO_PID: Map<String, PidType> = buildMap {
        PidType.values().forEach { pid ->
            put(normalizeHeader(pid.name), pid)
            put(normalizeHeader(pid.displayName), pid)
        }
        val aliases = mapOf(
            "rpm" to PidType.RPM, "speed" to PidType.SPEED, "coolanttemp" to PidType.COOLANT_TEMP,
            "voltage" to PidType.VOLTAGE, "shorttermfueltrim" to PidType.SHORT_TERM_FUEL_TRIM,
            "longtermfueltrim" to PidType.LONG_TERM_FUEL_TRIM, "maf" to PidType.MAF,
            "totalmisfires" to PidType.TOTAL_MISFIRES, "barometricpressure" to PidType.BAROMETRIC_PRESSURE,
            "engineoiltemp" to PidType.ENGINE_OIL_TEMP, "map" to PidType.MAP,
            "intakeairtemp" to PidType.INTAKE_AIR_TEMP, "o2voltageb1s1" to PidType.O2_VOLTAGE_B1S1,
            "o2voltageb2s1" to PidType.O2_VOLTAGE_B2S1, "throttleposition" to PidType.THROTTLE_POSITION,
            "shorttermfueltrim_bank_2" to PidType.SHORT_TERM_FUEL_TRIM_BANK_2,
            "shorttermfueltrimbank2" to PidType.SHORT_TERM_FUEL_TRIM_BANK_2,
            "longtermfueltrim_bank_2" to PidType.LONG_TERM_FUEL_TRIM_BANK_2,
            "longtermfueltrimbank2" to PidType.LONG_TERM_FUEL_TRIM_BANK_2,
            "commandedegr" to PidType.COMMANDED_EGR, "egrerror" to PidType.EGR_ERROR,
            "knockretard" to PidType.KNOCK_RETARD,
        )
        aliases.forEach { (key, pid) -> put(normalizeHeader(key), pid) }
    }
}
