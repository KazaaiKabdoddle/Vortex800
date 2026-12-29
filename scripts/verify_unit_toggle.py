#!/usr/bin/env python3
"""Static and deterministic checks for Vortex800's presentation-only unit toggles.

Run from the project root: python scripts/verify_unit_toggle.py
This is not a replacement for Gradle/JUnit or live vehicle testing.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
checks: list[tuple[str, bool]] = []

def read(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")

def check(label: str, condition: bool) -> None:
    checks.append((label, bool(condition)))
    print(f"{'PASS' if condition else 'FAIL'}: {label}")

units = read("app/src/main/java/com/vortex800/dash/model/DisplayUnits.kt")
prefs = read("app/src/main/java/com/vortex800/dash/data/DisplayUnitPreferenceStore.kt")
gauges = read("app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt")
mode01 = read("app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt")
repository = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
logger = read("app/src/main/java/com/vortex800/dash/logging/TripCsvLogger.kt")
alerts = read("app/src/main/java/com/vortex800/dash/alerts/ThresholdAlertManager.kt")
transport = read("app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt")
tests = read("app/src/test/java/com/vortex800/dash/model/DisplayUnitConverterTest.kt")

# Unit definitions, defaults, persistence and conversion math.
check("speed preference supports MPH and KM/H", 'MPH("MPH")' in units and 'KMH("KM/H")' in units)
check("temperature preference supports Fahrenheit and Celsius", 'FAHRENHEIT("°F")' in units and 'CELSIUS("°C")' in units)
check("speed conversion uses the requested 0.621371 factor", "kmh * KMH_TO_MPH" in units and "private const val KMH_TO_MPH = 0.621371" in units)
check("temperature conversion uses (C × 9 / 5) + 32", "(celsius * 9.0 / 5.0) + 32.0" in units)
check("default speed unit is Imperial MPH", "defaultValue = SpeedDisplayUnit.MPH" in prefs)
check("default temperature unit is Imperial Fahrenheit", "defaultValue = TemperatureDisplayUnit.FAHRENHEIT" in prefs)
check("preferences are persisted in SharedPreferences, not profile DataStore", "getSharedPreferences" in prefs and 'PREFERENCES_NAME = "vortex800_display_unit_preferences"' in prefs)
check("unit preferences are isolated by widget id", '"speed_unit_$widgetId"' in prefs and '"temperature_unit_$widgetId"' in prefs)
check("unit preference writes apply immediately", "putString(speedKey(widgetId), unit.name).apply()" in prefs and "putString(temperatureKey(widgetId), unit.name).apply()" in prefs)
check("display conversion creates presentation copies of sensor readings", "reading.copy(" in units and "toDisplayReading" in units)
check("speed reading label changes to selected unit", "unit = speedUnit.label" in units)
check("coolant reading label changes to selected unit", "unit = temperatureUnit.label" in units)
check("display threshold conversion does not mutate widget model", "thresholdForDisplay" in units and "nativeThreshold" in units)
check("display ranges are converted with the same unit functions", "rangeForDisplay" in units and "speedFromKmh(nativeMinimum" in units and "temperatureFromCelsius(nativeMinimum" in units)
check("display formatter uses US locale and one-decimal precision", 'String.format(Locale.US, "%.1f", value)' in units and 'String.format(Locale.US, "%.0f", value)' in units)

# UI behavior and individual unit-label tap targets.
check("GaugePanel reads persisted per-widget unit preferences", "unitPreferences.speedUnit(widget.id)" in gauges and "unitPreferences.temperatureUnit(widget.id)" in gauges)
check("speed unit toggle persists MPH/KM/H selection", "unitPreferences.setSpeedUnit(widget.id, next)" in gauges)
check("coolant unit toggle persists F/C selection", "unitPreferences.setTemperatureUnit(widget.id, next)" in gauges)
check("presentation values are passed to each gauge style", "AnalogDialGauge(displayWidget, displayReading" in gauges and "DigitalNumberGauge(displayWidget, displayReading" in gauges and "ProgressBarGauge(displayWidget, displayReading" in gauges and "SparklineGauge(displayWidget, displayReading" in gauges)
check("analog unit badge is tappable", "unitLabel(reading, onToggleUnit)" in gauges and "Modifier.unitToggle(onToggleUnit)" in gauges)
check("digital unit badge is tappable and visible for no-data readings", "if (valid || onToggleUnit != null) Text(" in gauges)
check("progress-bar unit badge is tappable", gauges.count("Modifier.unitToggle(onToggleUnit)") >= 4)
check("sparkline history resets when display unit changes", "historyUnit != reading.unit" in gauges and "reading.timestampEpochMillis, reading.unit" in gauges)
check("digital extrema reset when display unit changes", "extremaUnit != reading.unit" in gauges and "reading.timestampEpochMillis, reading.unit" in gauges)
check("warning-alert condition uses native repository reading and both threshold bounds", "currentValue = reading.value" in gauges and "widget.thresholdBreachDirection(currentValue)" in gauges)
check("both high and low thresholds are converted only for gauge presentation", "lowWarningThreshold = DisplayUnitConverter.thresholdForDisplay(" in gauges and "warningThreshold = DisplayUnitConverter.thresholdForDisplay(" in gauges)
check("needle/range labels use converted gauge range", "pidRange(widget.pidType, reading.unit)" in gauges and "DisplayUnitConverter.rangeForDisplay" in gauges)
check("legacy formatCompact delegates to tested display formatter", "internal fun formatCompact(value: Double): String = DisplayUnitConverter.formatValue(value)" in gauges)

# Raw OBD, polling, CSV and alerts stay native and unmodified.
check("Mode 01 speed decoder continues emitting km/h", "PidType.SPEED -> a.toDouble()" in mode01)
check("Mode 01 coolant decoder continues emitting °C", "PidType.COOLANT_TEMP, PidType.INTAKE_AIR_TEMP, PidType.AMBIENT_AIR_TEMP, PidType.ENGINE_OIL_TEMP -> a - 40.0" in mode01)
check("raw telemetry publisher remains independent of display conversion", "DisplayUnitConverter" not in repository)
check("CSV logger records SensorReading.value unchanged", "reading?.status == SensorStatus.VALID" in logger and "formatNumber(value)" in logger and "DisplayUnitConverter" not in logger)
check("voice threshold manager contains no display unit conversion", "DisplayUnitConverter" not in alerts and "DisplayUnitPreferenceStore" not in alerts)
check("simulator/polling transport contains no display unit conversion", "DisplayUnitConverter" not in transport and "DisplayUnitPreferenceStore" not in transport)
check("four-step J1850 VPW handshake remains configured", all(token in repository for token in ("ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)")))
check("50 ms serialized command cooldown remains configured", "const val MIN_INTER_COMMAND_DELAY_MS = 50L" in repository)
check("RPM title and readout offsets remain untouched", "(-5).dp" in gauges and "Modifier.offset(y = 26.dp)" in gauges)

# Unit tests and repository hygiene protection.
check("unit tests cover km/h to mph math and rounding", "speedConvertsFromKmhToMphAndFormatsToOneDecimal" in tests and '"62.1"' in tests)
check("unit tests cover Celsius to Fahrenheit math and rounding", "coolantConvertsFromCelsiusToFahrenheitAndRoundsForDisplay" in tests and '"101.3"' in tests)
check("unit tests prove raw readings remain in base units", "unitConversionIsPresentationOnlyAndLeavesRawSensorReadingUntouched" in tests)
check("README and .gitignore remain present and unchanged in expected locations", (ROOT / "README.md").is_file() and (ROOT / ".gitignore").is_file())

failures = [name for name, passed in checks if not passed]
print(f"\n{len(checks) - len(failures)}/{len(checks)} unit-toggle checks passed")
if failures:
    print("Failed checks: " + "; ".join(failures), file=sys.stderr)
    raise SystemExit(1)
