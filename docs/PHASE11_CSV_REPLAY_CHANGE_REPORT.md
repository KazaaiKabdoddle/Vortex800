# Vortex800 Phase 11 — Saved Trip CSV Replay Change Report

## Summary

Added saved CSV session replay on top of `Vortex800-PHASE10-USB-OTG.zip`. Replay feeds the existing repository sensor `StateFlow`s and Graphs history; it does not add a second OBD transport or modify live adapter command handling.

## Files changed

- `app/src/main/java/com/vortex800/dash/model/SensorReading.kt`
  - Added `ReadingSource.REPLAY`; existing `NONE`, `VEHICLE`, and `SIMULATOR` values remain.
- `app/src/main/java/com/vortex800/dash/replay/CsvReplayEngine.kt`
  - Added CSV parser for quoted fields, current full diagnostic exports, and legacy PID-only headers.
  - Maps available numeric cells to `VALID` replay readings. Blank, `No data`, malformed, and non-finite cells remain `NO_DATA` without inventing values.
  - Uses `Elapsed_Sec` when available, otherwise ISO timestamps or a one-second legacy fallback.
- `app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt`
  - Added replay state, frame timeline, play/pause, frame stepping, seeking, speed control, persisted session restore, and unload.
  - Loading a replay disconnects the existing transport/simulator. New live connections and Simulator Mode are blocked until replay is exited.
  - Existing four-command VPW handshake, 50 ms cooldown, polling decoder code, and transport implementations were not changed.
- `app/src/main/java/com/vortex800/dash/ui/CsvReplayBar.kt`
  - Added shared REPLAY badge, filename, Play/Pause, frame-step controls, speed choices, timeline slider, elapsed/total display, and Exit.
- `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`
  - Added CSV document picker and Load CSV buttons in the Dashboard header; displays replay controls above Dashboard and Graphs.
  - Simulator and recording controls are disabled while replay is active.
- `app/src/main/java/com/vortex800/dash/ui/GraphsScreen.kt`
  - Added its own Load CSV action and replay-aware timeline behavior.
- `app/src/main/java/com/vortex800/dash/ui/TelemetryGraphViewModel.kt`
  - Rebuilds graph points from all replay frames up to the selected index; added the Full Log time window.
- `app/src/test/java/com/vortex800/dash/replay/CsvReplayParserTest.kt`
  - Tests diagnostic and legacy CSVs, elapsed timing, no-data handling, quoted values, and all `PidType` enum headers.
- `scripts/verify_phase11_replay.py`
  - Added Phase 11 static guardrails.
- `README.md` and `docs/RELEASE_NOTES_v1.0.0.md`
  - Documented Saved Trip CSV Replay.

## Persistence

The most recently loaded CSV is copied to app-private storage and restored at startup. Exit Replay deletes that persisted session and returns the app to disconnected/standby state. No external storage permission is required; the system document picker provides access to user-selected files.

## Validation

Passed:

- Phase 11 replay static checks: **21/21**.
- Phase 2 guardrails: **28/28**.
- Phase 3 guardrails: **40/40**.
- Phase 9 Terminal guardrails: **21/21**.
- Phase 10 USB guardrails: **21/21**.
- Repository hygiene: **27/27**.
- Unit-toggle guardrails: **41/41**.
- Voltage/misfire/Mode 22 guardrails: **51/51**.
- Phase 6 guardrails: **39/39**.
- Graphs compile-fix guardrails: **6/6**.
- The CSV replay engine compiled with a local Kotlin compiler and the three parser test methods executed successfully using a local assertion harness.
- A parser smoke test confirmed two-frame timing and `No data` preservation.

## Not verified here

A full Android Gradle build/JUnit task and on-device UI test were **not run**. This project archive has no `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`, and no system Gradle executable is available in the environment. Parser-level checks and static checks are not a substitute for compiling the complete Android/Compose application or testing playback on a phone.

## Protected behavior

No changes were made to `ObdConnectionManager.kt`, Bluetooth SPP, Wi-Fi TCP probing, USB OTG serial transport, the Terminal sniffer, Mode 01/22 decoder implementations, or the live `TripCsvLogger` CSV schema. The initialization sequence remains `ATZ` → `ATE0` → `ATL0` → `ATSP2`, and the serialized 50 ms cooldown remains configured.
