package com.vortex800.dash.ui

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus

/** A real repository reading stored with the timestamp returned by the sensor StateFlow. */
internal data class TelemetryGraphPoint(
    val pid: PidType,
    val timestampEpochMillis: Long,
    val value: Double,
    val source: ReadingSource,
)

internal data class TelemetryGraphStats(
    val minimum: Double,
    val average: Double,
    val maximum: Double,
)

/** Pure, bounded history buffer. Invalid, stale, and non-finite values are never plotted. */
internal class TelemetryGraphHistory(
    private val retentionMillis: Long = MAX_RETENTION_MILLIS,
    private val maximumPoints: Int = MAX_POINTS,
) {
    private val points = mutableListOf<TelemetryGraphPoint>()
    private val latestTimestampByPid = mutableMapOf<PidType, Long>()
    private var acceptOnlyAfterEpochMillis: Long = Long.MIN_VALUE

    fun markBaseline(pid: PidType, timestampEpochMillis: Long) {
        latestTimestampByPid[pid] = maxOf(latestTimestampByPid[pid] ?: Long.MIN_VALUE, timestampEpochMillis)
    }

    fun append(readings: Map<PidType, SensorReading>, nowEpochMillis: Long): List<TelemetryGraphPoint> {
        readings.forEach { (pid, reading) ->
            val sampleTimestamp = reading.lastSuccessfulTimestampEpochMillis ?: reading.timestampEpochMillis
            val previousTimestamp = latestTimestampByPid[pid] ?: Long.MIN_VALUE
            if (sampleTimestamp <= previousTimestamp) return@forEach
            latestTimestampByPid[pid] = sampleTimestamp

            val value = reading.value
            if (sampleTimestamp <= acceptOnlyAfterEpochMillis ||
                reading.status != SensorStatus.VALID ||
                reading.source == ReadingSource.NONE ||
                value == null || !value.isFinite()
            ) return@forEach

            points += TelemetryGraphPoint(pid, sampleTimestamp, value, reading.source)
        }

        val cutoff = nowEpochMillis - retentionMillis
        points.removeAll { it.timestampEpochMillis < cutoff }
        if (points.size > maximumPoints) {
            points.subList(0, points.size - maximumPoints).clear()
        }
        return points.toList()
    }

    fun clear(nowEpochMillis: Long, currentReadings: Map<PidType, SensorReading>) {
        points.clear()
        latestTimestampByPid.clear()
        currentReadings.forEach { (pid, reading) ->
            markBaseline(pid, reading.lastSuccessfulTimestampEpochMillis ?: reading.timestampEpochMillis)
        }
        acceptOnlyAfterEpochMillis = nowEpochMillis
    }

    fun baseline(pid: PidType, reading: SensorReading) {
        markBaseline(pid, reading.lastSuccessfulTimestampEpochMillis ?: reading.timestampEpochMillis)
    }

    fun snapshot(): List<TelemetryGraphPoint> = points.toList()

    companion object {
        const val MAX_RETENTION_MILLIS: Long = 5 * 60 * 1000L
        const val MAX_POINTS: Int = 6_000
    }
}

internal fun telemetryGraphStats(values: List<Double>): TelemetryGraphStats? {
    val finiteValues = values.filter(Double::isFinite)
    if (finiteValues.isEmpty()) return null
    return TelemetryGraphStats(
        minimum = finiteValues.minOrNull() ?: return null,
        average = finiteValues.average(),
        maximum = finiteValues.maxOrNull() ?: return null,
    )
}

internal fun normalizeTelemetryGraphValue(value: Double, minimum: Double, maximum: Double): Float {
    if (!value.isFinite() || !minimum.isFinite() || !maximum.isFinite()) return 50f
    val range = maximum - minimum
    if (range <= 0.0) return 50f
    return (((value - minimum) / range) * 100.0).toFloat().coerceIn(0f, 100f)
}
