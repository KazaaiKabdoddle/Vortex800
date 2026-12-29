# Vortex800 v1.0.0 — Phase 4 Change Report

**Android application ID:** `com.vortex800.dash`  
**Version:** `1.0.0` (`versionCode 4`)  
**Target:** 2000 Chevrolet Silverado 1500 GMT800, 5.3L V8 / 4L60E  
**Protocol:** SAE J1850 VPW / GM Class 2

## Summary

Phase 4 extends the Phase 3 source tree with GM enhanced Mode 22 telemetry, in-memory trip CSV recording/export/sharing, and voice/audio threshold alerts. The custom canvas/editor and profile/theme persistence remain in place.

## 1. GM enhanced Mode 22 PIDs

Added `Mode22GmPidCommand : ObdCommand` and four additional `PidType` enum members:

| PID type | Requested DID(s) | Decoding |
|---|---|---|
| `TRANS_FLUID_TEMP` | `22 19 40`, fallback `22 11 BD` | `((A - 40) × 1.8) + 32` °F |
| `ENGINE_OIL_PRESSURE` | `22 11 5C` | `A × 0.578` psi |
| `KNOCK_RETARD` | `22 11 A6` | `A × 0.35156` degrees |
| `TOTAL_MISFIRES` | `22 12 06`, fallback `22 11 EA` | Unsigned byte or two-byte unsigned count |

The command's mode is `22` and its PID field is the four-hex-digit DID. The repository tries configured fallback DIDs in order if a reply is `No Data` or malformed. Missing/non-positive replies remain `No data`; the code does not synthesize real PCM values. Optional DID attempts run through the existing serialized command queue and the same 50 ms minimum post-command cooldown. The repository rechecks active widgets before each PID/DID transmission, so a removed or hidden panel does not leave a Mode 22 request queued.

`SimulatorEngine` now includes realistic, bounded demo ranges for all four new PID types. These values are synthetic and remain labelled as Simulator Mode data.

## 2. Trip CSV logger

Added `TripCsvLogger` and a `REC` / `STOP` action to the dashboard toolbar.

- Real connections record telemetry snapshots after a completed serialized PID polling cycle.
- Simulator Mode samples the active PIDs at 2 Hz (every 500 ms).
- CSV columns include `ISO_Timestamp`, `Elapsed_Sec`, and the active PID enum names. Invalid/missing readings use empty cells.
- Stopping opens an in-app export decision with **Save CSV**, **Share**, or **Discard**. Save uses Android `CreateDocument("text/csv")`; Share uses `Intent.ACTION_SEND` and an AndroidX `FileProvider` URI.
- Row buffers are in memory only; the CSV logger does not write logs to Preferences DataStore. After Stop, the logger releases duplicate row objects and retains only the export document until it is saved/shared/discarded.
- A prior unsaved log must be exported or discarded before a new recording starts, avoiding accidental replacement.

## 3. Audio / voice threshold alerts

Added `ThresholdAlertManager` using Android `TextToSpeech`, with `ToneGenerator` beep fallback when speech is not ready/available. An alert is eligible only when the widget enables `flashRedAboveThreshold`, a finite valid reading crosses the widget's threshold, and the dashboard is in Drive Mode. Per-PID alert cooldown is 30 seconds. The top toolbar speaker icon mutes/unmutes alerts; muting stops queued speech. `MainActivity.onDestroy()` calls `close()`, which stops and shuts down TTS and releases the tone generator.

## Compatibility safeguards retained

- The required connection handshake remains exactly `ResetAdapterCommand()` → `SetEchoCommand(Switcher.OFF)` → `SetLineFeedCommand(Switcher.OFF)` → `SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)` (`ATZ`, `ATE0`, `ATL0`, `ATSP2` on the ELM adapter).
- The repository has no CAN/auto-protocol fallback.
- All real OBD commands remain serialized and retain the existing 50 ms minimum command cooldown.
- Only the currently active dashboard PID list is polled.
- Existing Phase 3 dashboard canvas, drag/resize behavior, editor, profiles, theme presets, and DTC confirmation flow were retained.

## Files added or materially updated

- `app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt`
- `app/src/main/java/com/vortex800/dash/logging/TripCsvLogger.kt`
- `app/src/main/java/com/vortex800/dash/alerts/ThresholdAlertManager.kt`
- `app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt`
- `app/src/test/java/com/vortex800/dash/logging/TripCsvFormatterTest.kt`
- `app/src/main/res/xml/file_paths.xml`
- Updated `DashboardWidget.kt`, `Mode01PidCommand.kt`, `ObdRepository.kt`, `ObdConnectionManager.kt`, `GaugeComponents.kt`, `Vortex800App.kt`, `MainActivity.kt`, manifest, Gradle metadata, and verification scripts.

## Verification performed

- Phase 2 regression static checks: **26/26 passed**.
- Phase 3 regression static checks: **40/40 passed**.
- Phase 4 static checks: **36/36 passed**.
- Standalone Kotlin JVM smoke checks: **14 passed** for Mode 22 formulas, alternate DIDs, malformed/No Data responses, command mode/DID construction, CSV escaping, row recording, and output naming/format.
- `ThresholdAlertManager.kt` compiled against minimal Android API stubs as a syntax/type smoke check.
- Android manifest/resources XML and Gradle version catalog TOML parsing passed.
- ZIP archive integrity check passed after packaging.

## Validation boundary

A full Android Gradle build, APK creation, JUnit execution through Gradle, phone runtime validation, actual adapter/PCM Mode 22 support, TTS engine operation on-device, and Save/Share document-provider behavior were **not run in the packaging environment**. The available environment has no usable Gradle executable, configured Android SDK, or Gradle dependency cache. Stub compilation and static checks are not equivalent to a full Android build or real bench-PCM verification.
