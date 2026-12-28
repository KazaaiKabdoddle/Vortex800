package com.vortex800.dash.data

import android.content.Context
import android.content.SharedPreferences
import com.vortex800.dash.model.SpeedDisplayUnit
import com.vortex800.dash.model.TemperatureDisplayUnit

/** Small per-widget display preferences; deliberately separate from profile/DataStore and raw telemetry. */
class DisplayUnitPreferenceStore(context: Context) {
    private val preferences: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun speedUnit(widgetId: String): SpeedDisplayUnit = enumPreference(
        key = speedKey(widgetId),
        defaultValue = SpeedDisplayUnit.MPH,
        values = SpeedDisplayUnit.values(),
    )

    fun temperatureUnit(widgetId: String): TemperatureDisplayUnit = enumPreference(
        key = temperatureKey(widgetId),
        defaultValue = TemperatureDisplayUnit.FAHRENHEIT,
        values = TemperatureDisplayUnit.values(),
    )

    fun setSpeedUnit(widgetId: String, unit: SpeedDisplayUnit) {
        preferences.edit().putString(speedKey(widgetId), unit.name).apply()
    }

    fun setTemperatureUnit(widgetId: String, unit: TemperatureDisplayUnit) {
        preferences.edit().putString(temperatureKey(widgetId), unit.name).apply()
    }

    private fun <T : Enum<T>> enumPreference(
        key: String,
        defaultValue: T,
        values: Array<T>,
    ): T {
        val stored = preferences.getString(key, null) ?: return defaultValue
        return values.firstOrNull { it.name == stored } ?: defaultValue
    }

    private fun speedKey(widgetId: String) = "speed_unit_$widgetId"
    private fun temperatureKey(widgetId: String) = "temperature_unit_$widgetId"

    private companion object {
        const val PREFERENCES_NAME = "vortex800_display_unit_preferences"
    }
}
