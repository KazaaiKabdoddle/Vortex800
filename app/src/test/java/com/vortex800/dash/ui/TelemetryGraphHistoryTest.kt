package com.vortex800.dash.ui

import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryGraphHistoryTest {
    @Test
    fun recordsOnlyFreshValidFiniteSensorReadings() {
        val history = TelemetryGraphHistory()
        val accepted = history.append(
            mapOf(
                PidType.RPM to SensorReading(850.0, "rpm", 1_000L, ReadingSource.VEHICLE, SensorStatus.VALID),
                PidType.MAF to SensorReading(null, "g/s", 1_000L, ReadingSource.NONE, SensorStatus.NO_DATA),
                PidType.SPEED to SensorReading(Double.NaN, "km/h", 1_000L, ReadingSource.VEHICLE, SensorStatus.VALID),
            ),
            nowEpochMillis = 1_000L,
        )

        assertEquals(1, accepted.size)
        assertEquals(PidType.RPM, accepted.single().pid)
        assertEquals(850.0, accepted.single().value, 0.0)
    }

    @Test
    fun doesNotRecordSameStateFlowTimestampTwice() {
        val history = TelemetryGraphHistory()
        val reading = SensorReading(900.0, "rpm", 2_000L, ReadingSource.VEHICLE, SensorStatus.VALID)

        assertEquals(1, history.append(mapOf(PidType.RPM to reading), 2_000L).size)
        assertEquals(1, history.append(mapOf(PidType.RPM to reading), 2_100L).size)
    }

    @Test
    fun prunesHistoryOlderThanFiveMinutes() {
        val history = TelemetryGraphHistory(retentionMillis = 300_000L)
        val first = SensorReading(800.0, "rpm", 1_000L, ReadingSource.VEHICLE, SensorStatus.VALID)
        val second = SensorReading(1_000.0, "rpm", 301_001L, ReadingSource.VEHICLE, SensorStatus.VALID)

        history.append(mapOf(PidType.RPM to first), 1_000L)
        val retained = history.append(mapOf(PidType.RPM to second), 301_001L)

        assertEquals(1, retained.size)
        assertEquals(1_000.0, retained.single().value, 0.0)
    }

    @Test
    fun clearHistoryRejectsPreviouslyCachedReadings() {
        val history = TelemetryGraphHistory()
        val cached = SensorReading(750.0, "rpm", 5_000L, ReadingSource.VEHICLE, SensorStatus.VALID)
        history.append(mapOf(PidType.RPM to cached), 5_000L)
        history.clear(6_000L, mapOf(PidType.RPM to cached))

        assertTrue(history.append(mapOf(PidType.RPM to cached), 6_100L).isEmpty())
        val fresh = cached.copy(value = 760.0, timestampEpochMillis = 6_200L, lastSuccessfulTimestampEpochMillis = 6_200L)
        assertEquals(760.0, history.append(mapOf(PidType.RPM to fresh), 6_200L).single().value, 0.0)
    }

    @Test
    fun graphStatsAndOverlayNormalizationHandleConstantChannels() {
        val stats = telemetryGraphStats(listOf(1.0, 2.0, 3.0))
        assertEquals(1.0, stats?.minimum ?: Double.NaN, 0.0)
        assertEquals(2.0, stats?.average ?: Double.NaN, 0.0)
        assertEquals(3.0, stats?.maximum ?: Double.NaN, 0.0)
        assertNull(telemetryGraphStats(emptyList()))
        assertEquals(50f, normalizeTelemetryGraphValue(4.0, 4.0, 4.0), 0f)
        assertEquals(0f, normalizeTelemetryGraphValue(2.0, 2.0, 4.0), 0f)
        assertEquals(100f, normalizeTelemetryGraphValue(4.0, 2.0, 4.0), 0f)
    }
}
