# Vortex800 — Phase 8 Dedicated Live Telemetry Graphs

**Scope:** Add a dedicated Graphs bottom tab and read-only live chart UI using the existing `ObdRepository` sensor `StateFlow`s.

## What changed

- Added a fourth bottom navigation destination, **GRAPHS**, with the rounded `ShowChart` icon. Bottom labels are kept on one line, and the landscape navigation bar receives additional height for the fourth item.
- Added `GraphsScreen.kt` with horizontal filter chips for RPM, Speed, Coolant Temp, Voltage, STFT/LTFT for both banks, MAF, Throttle, Knock Retard, and Misfires. One to four channels can be selected.
- Added stacked Canvas cards (one per selected sensor) with independent autoscaled Y axes, current-readout/status badges, and Min / Avg / Max values.
- Added normalized 0–100% overlay plotting with a color legend, plus `30s`, `60s`, `3m`, and `5m` windows.
- Added Pause/Live, a paused-history scrub slider, and Clear History.
- Added a lifecycle `TelemetryGraphViewModel` and bounded history buffer. The buffer holds valid finite readings with their original `SensorReading` timestamps, retains at most five minutes (and at most 6,000 points), rejects repeated timestamps, and does not convert missing/unsupported/error data into zero.
- Speed and coolant samples remain stored in their repository/native units and are converted only for chart display using the existing `DisplayUnitConverter` and per-widget `DisplayUnitPreferenceStore` settings. When no corresponding dashboard widget exists, the graph defaults to MPH and °F.
- Chart cards and primary lines use the active `VortexTheme` colors; overlay series use distinguishable colors with the active theme accent as the first series.

## Polling / transport boundary

No polling, command, socket, adapter, or decoder implementation was changed. To make the selected Graphs channels live, `Vortex800App` passes the selected chart PIDs to the repository's existing `setActiveWidgets()` API while the Graphs tab is visible. The repository continues to use its same existing serialized poll loop, just-before-transmit active-PID check, protocol session, and 50 ms cooldown. The graph screen itself only collects `sensorFlow(pid)` StateFlows; it does not issue OBD commands or open a transport.

## Files changed or added

- Updated `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt` — fourth destination, navigation item, graph selected-PID state, and routing through the existing active-widget API.
- Added `app/src/main/java/com/vortex800/dash/ui/GraphsScreen.kt` — sensor chips, stacked/overlay Canvas graphs, stats, units, time selection, pause/live, scrub, and clear controls.
- Added `app/src/main/java/com/vortex800/dash/ui/TelemetryGraphViewModel.kt` — StateFlow collection and graph controls.
- Added `app/src/main/java/com/vortex800/dash/ui/TelemetryGraphHistory.kt` — bounded timestamped point buffer and graph math.
- Added `app/src/test/java/com/vortex800/dash/ui/TelemetryGraphHistoryTest.kt` — five regression tests for data validity, duplicate timestamps, retention, clearing, stats, and normalization.
- Updated `app/build.gradle.kts` and `gradle/libs.versions.toml` — lifecycle ViewModel Compose and rounded Material icon dependencies.
- Updated `scripts/verify_phase3.py` — adjusted its existing active-PID static assertion for the expanded navigation effect.
- Added `scripts/verify_phase8_graphs.py` — focused Phase 8 static regression checks.

## Protected files verified unchanged

The following source files compare byte-for-byte with the pre-Phase-8 project snapshot:

- `repository/ObdRepository.kt`
- `transport/ObdConnectionManager.kt`
- `obd/Mode01PidCommand.kt`
- `obd/Mode22GmPidCommand.kt`
- `model/DashboardProfile.kt`
- `model/DashboardWidget.kt`
- `ui/GaugeComponents.kt`
- `alerts/ThresholdAlertManager.kt`
- `obd/DtcDiagnosticReportExporter.kt`
- `logging/TripCsvLogger.kt`

Therefore the VPW handshake (`ATZ` → `ATE0` → `ATL0` → `ATSP2`), 50 ms command cooldown, Wi-Fi/Bluetooth connection implementations, Mode 01/22 decoders, voltage thresholds, DTC exporter, dashboard gauges, and trip CSV logger have no source changes in this Phase 8 update.

## Verification

- Existing and new static verification scripts: **415/415 checks passed across 16 scripts**.
- Pure Kotlin graph-history/ViewModel compile smoke test with dependency stubs: **passed**.
- Graph-history runtime smoke assertions: **9 passed**.
- New JUnit regression tests: **added (5); not run through Gradle**.
- Full Android Gradle compile / unit-test task: **Not tested**. The source archive does not include `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`, and this environment has no installed Gradle / Android SDK.
- APK build and phone UI verification: **Not tested**.
- Physical Wi-Fi/Bluetooth adapter and Silverado PCM: **Not tested**. The graph tab does not change adapter behavior, but live graph output should still be checked on the phone with a real connection.

## Known behavior

- A chart only plots readings with `SensorStatus.VALID`, a finite value, and a non-`NONE` source. Unsupported or missing channels show their current status and no fabricated line.
- The pause control freezes graph capture and scrolling, not the repository's normal live polling. On return to Live, the ViewModel baselines current sensor timestamps so values acquired during the paused interval are not back-filled into the chart.
- Clear History applies a timestamp barrier so already cached readings do not immediately repopulate the cleared chart.
