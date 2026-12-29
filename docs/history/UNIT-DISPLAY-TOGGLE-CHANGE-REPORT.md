# Vortex800 — Per-Widget Speed and Coolant Unit Toggle

## Summary

Added a persisted, presentation-only Imperial/Metric toggle for Vehicle Speed and Coolant Temperature. The default display units are MPH and °F for the 2000 Silverado profile. Users tap the unit badge on the relevant panel to switch between MPH / KM/H or °F / °C.

## Implementation

- `app/src/main/java/com/vortex800/dash/model/DisplayUnits.kt`
  - Defines `SpeedDisplayUnit` and `TemperatureDisplayUnit`.
  - Converts speed from the raw OBD base unit km/h using `0.621371` for MPH.
  - Converts coolant from the raw OBD base unit °C using `(C × 9 / 5) + 32` for °F.
  - Provides display-only `SensorReading` copies, threshold/range conversion for gauge rendering, and the existing one-decimal numeric formatting policy.
- `app/src/main/java/com/vortex800/dash/data/DisplayUnitPreferenceStore.kt`
  - Persists preferences in a dedicated SharedPreferences file, keyed by widget ID. It does not change dashboard profile DataStore or CSV log storage.
- `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt`
  - Loads each widget's preferred unit and adds tappable unit labels to every gauge style.
  - Converts only the reading copy passed to display components. Alert comparisons continue using the original repository reading and native-unit widget threshold.
  - Adjusts displayed ranges/threshold markers consistently and clears sparkline/session extrema when a display unit changes to avoid mixing units in one chart/statistic.
- `app/src/test/java/com/vortex800/dash/model/DisplayUnitConverterTest.kt`
  - Covers conversion math, one-decimal display rounding, range/threshold conversion, and the fact that raw `SensorReading` values remain untouched.
- `scripts/verify_unit_toggle.py`
  - Adds 40 targeted static checks for unit conversions, persistence, UI taps, and protected code paths.

## Explicitly preserved

- `Mode01PidCommand.kt` continues decoding Mode 01 speed as km/h and coolant as °C.
- `ObdRepository.kt`, `Mode22GmPidCommand.kt`, and `ObdConnectionManager.kt` are unchanged. The four-step SAE J1850 VPW handshake and 50 ms serialized command cooldown remain intact.
- `TripCsvLogger.kt` is unchanged and continues logging raw `SensorReading.value` from repository flows, not converted display values.
- `ThresholdAlertManager.kt` is unchanged; alert thresholds are checked using original native-unit readings.
- `.gitignore`, root `README.md`, all pre-existing `docs/history/` reports, adaptive launcher resources, `Vortex800App.kt`, `DashboardScreen.kt`, and the RPM gauge offsets (`-5.dp` title / `26.dp` readout) are unchanged.

## Verification

All existing static verifier scripts passed:

- Phase 2: 26/26
- Phase 3: 40/40
- Phase 4: 36/36
- Phase 6: 39/39
- AGP compile-fix: 12/12
- Header/icon: 27/27
- Header insets: 7/7
- Repository hygiene: 27/27
- System bars: 10/10
- Live voltage/misfire regression: 29/29
- New unit toggle checks: 40/40

**Total: 293/293 static checks passed** (253 existing + 40 new).

A standalone Kotlin smoke harness for `DisplayUnits.kt` passed 5/5 checks; the preference store compiled against minimal Android API stubs. The repository's new JUnit tests were added but a Gradle-driven JUnit run was not available here.

## Build and hardware validation limits

No full Android Gradle build, APK generation, emulator/device interaction test, or live vehicle test was performed in this environment. Confirm the unit tap behavior on the device and run the project build/tests locally. Values displayed in imperial units are presentation-only; repository state, alerts, and CSV data remain in the base units emitted by the OBD decoders.
