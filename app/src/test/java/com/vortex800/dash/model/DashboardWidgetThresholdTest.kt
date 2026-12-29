package com.vortex800.dash.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardWidgetThresholdTest {
    @Test
    fun voltageDefaultThresholdsKeepNormalChargingVoltageOutOfAlert() {
        val voltageWidget = DashboardDefaults.silveradoProfile().widgets.single { it.pidType == PidType.VOLTAGE }

        assertEquals(11.8, voltageWidget.lowWarningThreshold!!, 0.0)
        assertEquals(15.0, voltageWidget.warningThreshold!!, 0.0)
        assertEquals(ThresholdBreachDirection.LOW, voltageWidget.thresholdBreachDirection(11.8))
        assertEquals(ThresholdBreachDirection.LOW, voltageWidget.thresholdBreachDirection(11.7))
        assertNull(voltageWidget.thresholdBreachDirection(13.8))
        assertNull(voltageWidget.thresholdBreachDirection(14.5))
        assertEquals(ThresholdBreachDirection.HIGH, voltageWidget.thresholdBreachDirection(15.0))
        assertEquals(ThresholdBreachDirection.HIGH, voltageWidget.thresholdBreachDirection(15.2))
    }

    @Test
    fun absentLowThresholdRemainsDisabledForLegacySavedProfiles() {
        val original = DashboardDefaults.silveradoProfile()
        val encoded = DashboardProfileJson.encode(original)
        val legacyJson = encoded.replace(
            Regex("(?m)^\\s*\\\"lowWarningThreshold\\\": null,\\s*\\n"),
            "",
        )

        val decoded = DashboardProfileJson.decode(legacyJson)
        val voltageWidget = decoded.widgets.single { it.pidType == PidType.VOLTAGE }
        assertNull(voltageWidget.lowWarningThreshold)
    }

    @Test
    fun nullAndNonFiniteValuesNeverTriggerAThreshold() {
        val widget = DashboardWidget(
            pidType = PidType.VOLTAGE,
            lowWarningThreshold = 11.8,
            warningThreshold = 15.0,
        )

        assertNull(widget.thresholdBreachDirection(null))
        assertNull(widget.thresholdBreachDirection(Double.NaN))
        assertNull(widget.thresholdBreachDirection(Double.POSITIVE_INFINITY))
    }
}
