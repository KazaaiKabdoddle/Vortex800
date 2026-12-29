#!/usr/bin/env python3
"""Static regression guards for optional low/high dashboard warning thresholds."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def read(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")

widget = read("app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt")
profile = read("app/src/main/java/com/vortex800/dash/model/DashboardProfile.kt")
alerts = read("app/src/main/java/com/vortex800/dash/alerts/ThresholdAlertManager.kt")
gauges = read("app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt")
editor = read("app/src/main/java/com/vortex800/dash/ui/WidgetEditorSheet.kt")
app = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
tests = read("app/src/test/java/com/vortex800/dash/model/DashboardWidgetThresholdTest.kt")

checks: list[tuple[str, bool]] = []
def check(label: str, condition: bool) -> None:
    checks.append((label, bool(condition)))
    print(f"{'PASS' if condition else 'FAIL'}: {label}")

check("low warning threshold is optional and backwards-compatible", "val lowWarningThreshold: Double? = null" in widget)
check("shared threshold predicate uses inclusive low and high bounds", "value <= it" in widget and "value >= it" in widget)
check("default Silverado voltage limits are 11.8 V low and 15.0 V high", "lowWarningThreshold = 11.8" in profile and "warningThreshold = 15.0" in profile)
check("threshold manager uses the shared low/high breach predicate", "widget.thresholdBreachDirection(value)" in alerts and "ThresholdBreachDirection.LOW" in widget and "ThresholdBreachDirection.HIGH" in widget)
check("voltage low spoken wording is explicit", '"Warning: Control Module Voltage $directionLabel, $voltage volts"' in alerts and '"low" else "high"' in alerts)
check("native threshold evaluation remains independent of display conversion", "widget.thresholdBreachDirection(currentValue)" in gauges and "thresholdBreachDirection" in alerts)
check("digital alert badge is in its title header instead of bottom overlay", 'if (isAlert) {' in gauges and 'widget.gaugeStyle != GaugeStyle.DIGITAL_NUMBER' in gauges and "ALERT" in gauges)
check("digital header badge preserves the existing alert flash", "alertFlashAlpha: Float" in gauges and "copy(alpha = alertFlashAlpha)" in gauges)
check("widget editor exposes and saves both threshold fields", 'Text("High Warning Threshold' in editor and 'Text("Low Warning Threshold' in editor and "lowWarningThreshold = lowThresholdText.toDoubleOrNull()" in editor)
check("profile import validates the optional lower threshold", "widget.lowWarningThreshold == null || widget.lowWarningThreshold.isFinite()" in app)
check("regression tests cover defaults, threshold edges, invalid readings, and legacy profiles", all(x in tests for x in ("voltageDefaultThresholdsKeepNormalChargingVoltageOutOfAlert", "absentLowThresholdRemainsDisabledForLegacySavedProfiles", "nullAndNonFiniteValuesNeverTriggerAThreshold")))

failed = [label for label, passed in checks if not passed]
print(f"\n{len(checks) - len(failed)}/{len(checks)} voltage-threshold checks passed")
if failed:
    raise SystemExit(1)
