package com.vortex800.dash.model

import kotlinx.serialization.Serializable
import java.util.UUID

/** Persistable dashboard configuration. Runtime sensor values are deliberately not stored here. */
@Serializable
data class DashboardProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "2000 Silverado VPW",
    val themePreset: DashboardThemePreset = DashboardThemePreset.SILVERADO_VFD_TEAL_GREEN,
    val globalAccentColorHex: String = themePreset.defaultAccentColorHex,
    val globalBackgroundColorHex: String = themePreset.defaultBackgroundColorHex,
    val globalTextColorHex: String = themePreset.defaultTextColorHex,
    val widgets: List<DashboardWidget> = emptyList(),
    val snapToGrid: Boolean = true,
    val gridSizeDp: Int = 8,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val updatedAtEpochMillis: Long = System.currentTimeMillis(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

@Serializable
enum class DashboardThemePreset(
    val displayName: String,
    val defaultAccentColorHex: String,
    val defaultBackgroundColorHex: String,
    val defaultTextColorHex: String,
) {
    SILVERADO_VFD_TEAL_GREEN("2000 Silverado VFD Teal/Green", "#00E5A8", "#071110", "#E8FFF8"),
    AMBER_NIGHT("Amber Night", "#FFB300", "#100C06", "#FFF1D1"),
    MIDNIGHT_CARBON("Midnight Carbon", "#36C5F0", "#0A0D12", "#F0F4F8"),
    DAYLIGHT_HIGH_CONTRAST("Daylight High-Contrast", "#00695C", "#FFFFFF", "#101820"),
    CUSTOM("Custom", "#00E5A8", "#071110", "#E8FFF8"),
}

/** Initial editable profile factory; these are layout defaults, not sensor readings. */
object DashboardDefaults {
    fun silveradoProfile(): DashboardProfile = DashboardProfile(
        name = "2000 Silverado VPW",
        themePreset = DashboardThemePreset.SILVERADO_VFD_TEAL_GREEN,
        widgets = listOf(
            DashboardWidget(
                pidType = PidType.RPM,
                gaugeStyle = GaugeStyle.ANALOG_DIAL,
                xOffsetDp = 16f,
                yOffsetDp = 16f,
                widthDp = 176f,
                heightDp = 168f,
                warningThreshold = 5000.0,
                landscapeXOffsetDp = 8f,
                landscapeYOffsetDp = 8f,
                landscapeWidthDp = 164f,
                landscapeHeightDp = 176f,
            ),
            DashboardWidget(
                pidType = PidType.SPEED,
                gaugeStyle = GaugeStyle.DIGITAL_NUMBER,
                xOffsetDp = 204f,
                yOffsetDp = 16f,
                widthDp = 144f,
                heightDp = 80f,
                warningThreshold = 105.0,
                landscapeXOffsetDp = 178f,
                landscapeYOffsetDp = 8f,
                landscapeWidthDp = 136f,
                landscapeHeightDp = 88f,
            ),
            DashboardWidget(
                pidType = PidType.COOLANT_TEMP,
                gaugeStyle = GaugeStyle.PROGRESS_BAR,
                xOffsetDp = 204f,
                yOffsetDp = 104f,
                widthDp = 144f,
                heightDp = 80f,
                warningThreshold = 110.0,
                landscapeXOffsetDp = 320f,
                landscapeYOffsetDp = 8f,
                landscapeWidthDp = 136f,
                landscapeHeightDp = 88f,
            ),
            DashboardWidget(
                pidType = PidType.VOLTAGE,
                gaugeStyle = GaugeStyle.DIGITAL_NUMBER,
                xOffsetDp = 16f,
                yOffsetDp = 192f,
                widthDp = 160f,
                heightDp = 80f,
                lowWarningThreshold = 11.8,
                warningThreshold = 15.0,
                landscapeXOffsetDp = 462f,
                landscapeYOffsetDp = 8f,
                landscapeWidthDp = 136f,
                landscapeHeightDp = 88f,
            ),
            DashboardWidget(
                pidType = PidType.SHORT_TERM_FUEL_TRIM,
                gaugeStyle = GaugeStyle.SPARKLINE_GRAPH,
                xOffsetDp = 184f,
                yOffsetDp = 192f,
                widthDp = 164f,
                heightDp = 96f,
                landscapeXOffsetDp = 178f,
                landscapeYOffsetDp = 104f,
                landscapeWidthDp = 136f,
                landscapeHeightDp = 88f,
            ),
            DashboardWidget(
                pidType = PidType.LONG_TERM_FUEL_TRIM,
                gaugeStyle = GaugeStyle.DIGITAL_NUMBER,
                xOffsetDp = 16f,
                yOffsetDp = 296f,
                widthDp = 160f,
                heightDp = 80f,
                landscapeXOffsetDp = 320f,
                landscapeYOffsetDp = 104f,
                landscapeWidthDp = 136f,
                landscapeHeightDp = 88f,
            ),
            DashboardWidget(
                pidType = PidType.MAF,
                gaugeStyle = GaugeStyle.DIGITAL_NUMBER,
                xOffsetDp = 184f,
                yOffsetDp = 296f,
                widthDp = 164f,
                heightDp = 80f,
                landscapeXOffsetDp = 462f,
                landscapeYOffsetDp = 104f,
                landscapeWidthDp = 136f,
                landscapeHeightDp = 88f,
            ),
        ),
    )
}
