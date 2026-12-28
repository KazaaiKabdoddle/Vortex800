package com.vortex800.dash.model

/** Runtime telemetry; deliberately separate from saved dashboard layout/profile JSON. */
data class SensorReading(
    val value: Double? = null,
    val unit: String,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
    val source: ReadingSource = ReadingSource.NONE,
    val status: SensorStatus = SensorStatus.WAITING,
    val rawResponse: String? = null,
)

enum class ReadingSource { NONE, VEHICLE, SIMULATOR }

enum class SensorStatus { WAITING, VALID, NO_DATA, ERROR }
