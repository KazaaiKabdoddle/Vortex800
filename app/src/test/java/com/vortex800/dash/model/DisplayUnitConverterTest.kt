package com.vortex800.dash.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayUnitConverterTest {
    @Test
    fun speedConvertsFromKmhToMphAndFormatsToOneDecimal() {
        assertEquals(62.1371, DisplayUnitConverter.speedFromKmh(100.0, SpeedDisplayUnit.MPH), 0.000001)
        assertEquals("62.1", DisplayUnitConverter.formatValue(DisplayUnitConverter.speedFromKmh(100.0, SpeedDisplayUnit.MPH)))
        assertEquals(100.0, DisplayUnitConverter.speedFromKmh(100.0, SpeedDisplayUnit.KMH), 0.000001)
        assertEquals("100", DisplayUnitConverter.formatValue(100.0))
    }

    @Test
    fun coolantConvertsFromCelsiusToFahrenheitAndRoundsForDisplay() {
        assertEquals(68.0, DisplayUnitConverter.temperatureFromCelsius(20.0, TemperatureDisplayUnit.FAHRENHEIT), 0.000001)
        assertEquals("68", DisplayUnitConverter.formatValue(DisplayUnitConverter.temperatureFromCelsius(20.0, TemperatureDisplayUnit.FAHRENHEIT)))
        assertEquals(101.3, DisplayUnitConverter.temperatureFromCelsius(38.5, TemperatureDisplayUnit.FAHRENHEIT), 0.000001)
        assertEquals("101.3", DisplayUnitConverter.formatValue(DisplayUnitConverter.temperatureFromCelsius(38.5, TemperatureDisplayUnit.FAHRENHEIT)))
        assertEquals(38.5, DisplayUnitConverter.temperatureFromCelsius(38.5, TemperatureDisplayUnit.CELSIUS), 0.000001)
    }

    @Test
    fun unitConversionIsPresentationOnlyAndLeavesRawSensorReadingUntouched() {
        val rawSpeed = SensorReading(value = 100.0, unit = "km/h", source = ReadingSource.VEHICLE, status = SensorStatus.VALID)
        val shownSpeed = DisplayUnitConverter.toDisplayReading(
            PidType.SPEED, rawSpeed, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT,
        )
        assertEquals(100.0, rawSpeed.value!!, 0.000001)
        assertEquals("km/h", rawSpeed.unit)
        assertEquals(62.1371, shownSpeed.value!!, 0.000001)
        assertEquals("MPH", shownSpeed.unit)

        val rawCoolant = SensorReading(value = 90.0, unit = "°C", source = ReadingSource.VEHICLE, status = SensorStatus.VALID)
        val shownCoolant = DisplayUnitConverter.toDisplayReading(
            PidType.COOLANT_TEMP, rawCoolant, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT,
        )
        assertEquals(90.0, rawCoolant.value!!, 0.000001)
        assertEquals("°C", rawCoolant.unit)
        assertEquals(194.0, shownCoolant.value!!, 0.000001)
        assertEquals("°F", shownCoolant.unit)
    }

    @Test
    fun thresholdAndRangesUseTheSameDisplayConversion() {
        assertEquals(
            62.1371,
            DisplayUnitConverter.thresholdForDisplay(PidType.SPEED, 100.0, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT)!!,
            0.000001,
        )
        val speedRange = DisplayUnitConverter.rangeForDisplay(PidType.SPEED, 0.0, 200.0, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT)
        assertEquals(124.2742, speedRange.second, 0.000001)
        val coolantRange = DisplayUnitConverter.rangeForDisplay(PidType.COOLANT_TEMP, -40.0, 150.0, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT)
        assertEquals(-40.0, coolantRange.first, 0.000001)
        assertEquals(302.0, coolantRange.second, 0.000001)
    }

    @Test
    fun unrelatedPidsStayInTheirOriginalUnitAndValue() {
        val rawRpm = SensorReading(value = 1726.0, unit = "rpm", source = ReadingSource.VEHICLE, status = SensorStatus.VALID)
        val shownRpm = DisplayUnitConverter.toDisplayReading(
            PidType.RPM, rawRpm, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT,
        )
        assertEquals(rawRpm, shownRpm)
    }
}
