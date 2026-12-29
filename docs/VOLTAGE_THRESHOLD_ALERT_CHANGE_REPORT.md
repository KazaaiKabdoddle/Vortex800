# Vortex800 — Voltage Threshold Alerts and Digital Gauge Badge Fix

**Target:** 2000 Chevrolet Silverado 1500, 5.3L LM7 / GM P01 / SAE J1850 VPW  
**Baseline source:** `Vortex800-DTC-SAVE-DETECTIONS.zip` (includes the Wi-Fi TCP selector and DTC Save Detections feature)  
**Scope:** Low/high dashboard warning thresholds, voltage alert wording, widget editor inputs, and digital-gauge ALERT badge placement.

## Summary

The previous implementation supported only one upper warning threshold. The default Control Module Voltage widget had `warningThreshold = 11.8`, so a normal charging voltage above 11.8 V was treated as an over-threshold/high alert. The voice-alert manager also tracked only readings above the single upper threshold. The Digital Number gauge's ALERT badge was drawn at the bottom-right of the parent card, where it could cover the `MAX` session-value label.

This update adds an optional lower threshold while retaining `warningThreshold` as the upper limit. The lower threshold defaults to `null`, so older saved dashboard profiles retain their previous behavior.

## Changes made

### Model and default profile

- `DashboardWidget` now has `lowWarningThreshold: Double? = null`.
- Added one shared finite-value threshold evaluator. Low alerts use inclusive `value <= lowWarningThreshold`; high alerts use inclusive `value >= warningThreshold`.
- Existing `warningThreshold` remains the upper boundary.
- In the existing factory `DashboardDefaults.silveradoProfile()` (the actual factory in this source tree; there is no `DashboardProfile.defaultSilverado()` method), the Control Module Voltage widget now uses:
  - Low warning: **11.8 V**
  - High warning: **15.0 V**
- Normal 13.8–14.5 V charging readings are between the configured boundaries and do not trigger an alert.
- The default `null` value for the new property allows older serialized profiles that omit the field to decode with low alerts disabled.

### Voice alert manager

- `ThresholdAlertManager` now detects both low and high threshold crossings.
- Crossing direction is tracked separately so a low-to-high transition is recognized correctly.
- Voltage low wording is: `Warning: Control Module Voltage low, [value] volts`.
- Voltage high wording is: `Warning: Control Module Voltage high, [value] volts`.
- Voltage values are spoken to one decimal place.
- Existing per-PID 30-second cooldown, Drive Mode requirement, mute behavior, TextToSpeech path, and tone fallback are retained.

### Gauge display and badge placement

- `GaugePanel` uses the shared low/high threshold evaluator for alert color state.
- The presentation-only widget copy carries both converted thresholds. Runtime alert evaluation still uses the original native sensor reading.
- The Digital Number gauge now places its ALERT pill in the top-right header row beside the title, instead of over the bottom-right MAX label.
- The badge keeps its existing flashing behavior. Other gauge styles retain their existing parent-card badge placement.

### Widget editor and import validation

- The actual editor composable is in `WidgetEditorSheet.kt` (separate from `Vortex800App.kt` in this project). It now exposes **High Warning Threshold** and **Low Warning Threshold** fields in the PID's native units.
- Saving the editor writes both values to the widget.
- The alert toggle wording now refers to warning limits.
- `Vortex800App.kt` now validates that an imported low threshold is finite, just as it already did for the upper threshold.

## Files modified or added

### Kotlin production files

1. `app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt`
2. `app/src/main/java/com/vortex800/dash/model/DashboardProfile.kt`
3. `app/src/main/java/com/vortex800/dash/alerts/ThresholdAlertManager.kt`
4. `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt`
5. `app/src/main/java/com/vortex800/dash/ui/WidgetEditorSheet.kt`
6. `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`

### Tests and verification scripts

- Added `app/src/test/java/com/vortex800/dash/model/DashboardWidgetThresholdTest.kt` covering default voltage thresholds, inclusive low/high boundary behavior, normal charging voltage, non-finite/missing values, and legacy JSON without the new field.
- Added `scripts/verify_voltage_thresholds.py` with 10 focused static checks.
- Updated existing static verification expectations in `verify_compile_fix.py`, `verify_phase3.py`, `verify_phase4.py`, and `verify_unit_toggle.py` to reflect the new low/high behavior.

## Protected paths checked

A file comparison against the pre-change source archive confirmed these files are byte-for-byte unchanged:

- `ObdRepository.kt`
- `ObdConnectionManager.kt`
- `Mode01PidCommand.kt`
- `Mode22GmPidCommand.kt`
- `DtcDiagnosticReportExporter.kt`
- `TripCsvLogger.kt`

No OBD polling, command scheduling, connection management, Wi-Fi TCP, Bluetooth SPP, Mode 01/22 decoding, DTC export, or trip CSV logging code was changed. The four-step J1850 VPW handshake and 50 ms command cooldown remain in the unchanged repository source.

## Verification results

| Check | Result |
|---|---:|
| Existing and updated static verification scripts | **358/358 passed** |
| New voltage-threshold static checks | **11/11 passed** |
| Total static checks | **369/369 passed across 15 scripts** |
| Targeted Kotlin model compile and threshold smoke checks | **Passed** using a minimal local `@Serializable` annotation stub |
| Full Gradle/JUnit test task | **Not run** |
| Full Android debug build / APK | **Not run** |
| Phone TTS / physical voltage-alert behavior | **Not tested** |
| Actual Silverado charging-system validation | **Not tested** |

The Kotlin smoke check compiled `DashboardWidget.kt` and `DashboardProfile.kt` and exercised the threshold boundary logic. It is not a substitute for Android Studio's full Kotlin/Compose compilation or the JUnit test task.

The source archive does not contain `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`; the working environment also has no installed Gradle executable or Android SDK. Therefore no full project build is claimed. The user should run Gradle sync, unit tests, and Build APK in Android Studio against this updated source.

## Recovery

The original source archive was preserved before editing as `Vortex800-BEFORE-VOLTAGE-THRESHOLD-ALERT-FIX.zip`. No APK, signing key, or signing configuration was changed.
