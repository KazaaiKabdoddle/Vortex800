package com.vortex800.dash.model

/** Runtime telemetry; deliberately separate from saved dashboard layout/profile JSON. */
data class SensorReading(
    val value: Double? = null,
    val unit: String,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
    val source: ReadingSource = ReadingSource.NONE,
    val status: SensorStatus = SensorStatus.WAITING,
    val rawResponse: String? = null,
    /** Epoch timestamp of the most recent successfully decoded sample; retained when a query fails. */
    val lastSuccessfulTimestampEpochMillis: Long? = if (status == SensorStatus.VALID) timestampEpochMillis else null,
    /** Human-readable request/decoding context; never substitutes for a real measurement. */
    val errorMessage: String? = null,
)

enum class ReadingSource { NONE, VEHICLE, SIMULATOR, REPLAY }

enum class SensorStatus { WAITING, VALID, NO_DATA, UNSUPPORTED, ERROR }
