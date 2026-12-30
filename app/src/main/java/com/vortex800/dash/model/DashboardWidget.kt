package com.vortex800.dash.model

import kotlinx.serialization.Serializable
import java.util.UUID

/** A single user-configurable panel in the dashboard canvas. Coordinates and dimensions are dp. */
@Serializable
data class DashboardWidget(
    val id: String = UUID.randomUUID().toString(),
    val pidType: PidType = PidType.RPM,
    val gaugeStyle: GaugeStyle = GaugeStyle.ANALOG_DIAL,
    val xOffsetDp: Float = 16f,
    val yOffsetDp: Float = 16f,
    val widthDp: Float = 176f,
    val heightDp: Float = 160f,
    /** Upper warning threshold in the native unit for [pidType]; null disables the upper limit. */
    val warningThreshold: Double? = null,
    /** Optional lower alert boundary in the native unit for [pidType]. */
    val lowWarningThreshold: Double? = null,
    val flashRedAboveThreshold: Boolean = true,
    val accentColorHex: String = "#00E5A8",
    val backgroundColorHex: String = "#10191B",
    val textColorHex: String = "#E8FFF8",
    /** True means this widget renders with the profile theme; false uses its custom hex colors. */
    val useGlobalTheme: Boolean = true,
    /** Landscape-only geometry. Null values indicate that the widget needs an automatic landscape placement. */
    val landscapeXOffsetDp: Float? = null,
    val landscapeYOffsetDp: Float? = null,
    val landscapeWidthDp: Float? = null,
    val landscapeHeightDp: Float? = null,
)

/** Direction in which a valid reading crossed a configured warning boundary. */
internal enum class ThresholdBreachDirection {
    LOW,
    HIGH,
}

/** Returns the active threshold direction for a finite reading, or null when it is in range. */
internal fun DashboardWidget.thresholdBreachDirection(value: Double?): ThresholdBreachDirection? {
    if (value == null || !value.isFinite()) return null
    val lowBreached = lowWarningThreshold?.let { value <= it } == true
    val highBreached = warningThreshold?.let { value >= it } == true
    return when {
        lowBreached -> ThresholdBreachDirection.LOW
        highBreached -> ThresholdBreachDirection.HIGH
        else -> null
    }
}

@Serializable
enum class GaugeStyle {
    ANALOG_DIAL,
    DIGITAL_NUMBER,
    PROGRESS_BAR,
    SPARKLINE_GRAPH,
}

/** Standard OBD-II Mode 01 PIDs covered by the bundled kotlin-obd-api command catalog. */
@Serializable
enum class PidType(
    /** Standard Mode 01 PID; null for GM manufacturer-specific Mode 22 data identifiers. */
    val mode01Pid: Int?,
    val displayName: String,
    val unit: String,
    /** Ordered fallback DIDs for custom GM Mode 22 requests. */
    val mode22Dids: List<Int> = emptyList(),
) {
    ENGINE_LOAD(0x04, "Engine Load", "%"),
    COOLANT_TEMP(0x05, "Coolant Temperature", "°C"),
    SHORT_TERM_FUEL_TRIM(0x06, "Short-Term Fuel Trim B1", "%"),
    LONG_TERM_FUEL_TRIM(0x07, "Long-Term Fuel Trim B1", "%"),
    SHORT_TERM_FUEL_TRIM_BANK_2(0x08, "Short-Term Fuel Trim B2", "%"),
    LONG_TERM_FUEL_TRIM_BANK_2(0x09, "Long-Term Fuel Trim B2", "%"),
    FUEL_PRESSURE(0x0A, "Fuel Pressure", "kPa"),
    MAP(0x0B, "Intake Manifold Pressure", "kPa"),
    RPM(0x0C, "Engine RPM", "rpm"),
    SPEED(0x0D, "Vehicle Speed", "km/h"),
    TIMING_ADVANCE(0x0E, "Timing Advance", "°"),
    INTAKE_AIR_TEMP(0x0F, "Intake Air Temperature", "°C"),
    MAF(0x10, "Mass Air Flow", "g/s"),
    THROTTLE_POSITION(0x11, "Throttle Position", "%"),
    O2_VOLTAGE_B1S1(0x14, "O2 Sensor B1S1", "V"),
    O2_VOLTAGE_B2S1(0x18, "O2 Sensor B2S1", "V"),
    COMMANDED_EGR(0x2C, "Commanded EGR", "%"),
    EGR_ERROR(0x2D, "EGR Error", "%"),
    FUEL_LEVEL(0x2F, "Fuel Level", "%"),
    BAROMETRIC_PRESSURE(0x33, "Barometric Pressure", "kPa"),
    VOLTAGE(0x42, "Control Module Voltage", "V"),
    AMBIENT_AIR_TEMP(0x46, "Ambient Air Temperature", "°C"),
    ENGINE_OIL_TEMP(0x5C, "Engine Oil Temperature", "°C"),
    FUEL_CONSUMPTION_RATE(0x5E, "Fuel Consumption Rate", "L/h"),

    // GM-enhanced values are included in the UI only when the DID and scale have a known basis.
    // Transmission temperature and oil-pressure DID 115C are retained as saved profile enum values,
    // but their target-OSID DID/scaling evidence is incomplete, so they must report Unsupported.
    TRANS_FLUID_TEMP(null, "Transmission Fluid Temp (unverified)", "°F"),
    ENGINE_OIL_PRESSURE(null, "Engine Oil Pressure (unverified scale)", "psi"),
    KNOCK_RETARD(null, "Knock Retard", "°", listOf(0x11A6)),
    TOTAL_MISFIRES(null, "Current Misfire Counter (short window)", "count", listOf(0x1200));

    val isMode22: Boolean get() = mode22Dids.isNotEmpty()

    /** Compact sensor name for constrained selector chips and compact displays. */
    val shortLabel: String get() = when (this) {
        O2_VOLTAGE_B1S1 -> "O2 B1S1"
        O2_VOLTAGE_B2S1 -> "O2 B2S1"
        COMMANDED_EGR -> "EGR Cmd"
        EGR_ERROR -> "EGR Err"
        else -> displayName
    }
}
