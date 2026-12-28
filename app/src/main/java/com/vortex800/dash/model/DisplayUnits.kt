package com.vortex800.dash.model

import java.util.Locale

/** Presentation-only speed units. SensorReading values remain in standard OBD units (km/h). */
enum class SpeedDisplayUnit(val label: String) {
    MPH("MPH"),
    KMH("KM/H"),
}

/** Presentation-only coolant units. SensorReading values remain in standard OBD units (°C). */
enum class TemperatureDisplayUnit(val label: String) {
    FAHRENHEIT("°F"),
    CELSIUS("°C"),
}

/** Pure presentation conversion helpers; callers must not feed converted values to OBD, alerts, or CSV. */
object DisplayUnitConverter {
    fun speedFromKmh(kmh: Double, unit: SpeedDisplayUnit): Double = when (unit) {
        SpeedDisplayUnit.MPH -> kmh * KMH_TO_MPH
        SpeedDisplayUnit.KMH -> kmh
    }

    fun temperatureFromCelsius(celsius: Double, unit: TemperatureDisplayUnit): Double = when (unit) {
        TemperatureDisplayUnit.FAHRENHEIT -> (celsius * 9.0 / 5.0) + 32.0
        TemperatureDisplayUnit.CELSIUS -> celsius
    }

    fun toDisplayReading(
        pidType: PidType,
        reading: SensorReading,
        speedUnit: SpeedDisplayUnit,
        temperatureUnit: TemperatureDisplayUnit,
    ): SensorReading = when (pidType) {
        PidType.SPEED -> reading.copy(
            value = reading.value?.let { speedFromKmh(it, speedUnit) },
            unit = speedUnit.label,
        )
        PidType.COOLANT_TEMP -> reading.copy(
            value = reading.value?.let { temperatureFromCelsius(it, temperatureUnit) },
            unit = temperatureUnit.label,
        )
        else -> reading
    }

    /** Convert the model's native-unit threshold only for drawing the gauge. Runtime alert checks use the original. */
    fun thresholdForDisplay(
        pidType: PidType,
        nativeThreshold: Double?,
        speedUnit: SpeedDisplayUnit,
        temperatureUnit: TemperatureDisplayUnit,
    ): Double? = nativeThreshold?.let { threshold ->
        when (pidType) {
            PidType.SPEED -> speedFromKmh(threshold, speedUnit)
            PidType.COOLANT_TEMP -> temperatureFromCelsius(threshold, temperatureUnit)
            else -> threshold
        }
    }

    fun rangeForDisplay(
        pidType: PidType,
        nativeMinimum: Double,
        nativeMaximum: Double,
        speedUnit: SpeedDisplayUnit,
        temperatureUnit: TemperatureDisplayUnit,
    ): Pair<Double, Double> = when (pidType) {
        PidType.SPEED -> speedFromKmh(nativeMinimum, speedUnit) to speedFromKmh(nativeMaximum, speedUnit)
        PidType.COOLANT_TEMP -> temperatureFromCelsius(nativeMinimum, temperatureUnit) to
            temperatureFromCelsius(nativeMaximum, temperatureUnit)
        else -> nativeMinimum to nativeMaximum
    }

    /** Matches the dashboard's existing display precision: whole numbers as integers, otherwise one decimal. */
    fun formatValue(value: Double): String = when {
        !value.isFinite() -> "—"
        value % 1.0 == 0.0 -> String.format(Locale.US, "%.0f", value)
        else -> String.format(Locale.US, "%.1f", value)
    }

    private const val KMH_TO_MPH = 0.621371
}
