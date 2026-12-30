# Vortex800 Phase 9 — Terminal / Raw Sniffer Change Report

## Implemented

- Added a fifth bottom-navigation destination, **Terminal**, with a rounded Code icon and weighted navigation-item sizing for the five-tab row.
- Added `TerminalScreen.kt` with raw AT / OBD command entry, Send, Silverado / GM P01 quick probes, background-traffic capture toggle, ATMA monitor controls, Clear, and Android `CreateDocument("text/plain")` export.
- Added a thread-safe `StateFlow` capture buffer in `ObdRepository`, capped to the most recent 500 TX/RX frames. Entries contain `HH:mm:ss.SSS` timestamps, `BT` / `WIFI` / `SIM` source tags, direction, payload, and header context.
- Wrapped the existing transport streams to observe command bytes and response text without replacing the Bluetooth SPP or Wi-Fi TCP connection pipeline.
- Routed manual AT / OBD commands through the existing `commandMutex` and `executeRawAdapterCommandLocked` path, preserving the 50 ms completion-to-next-command cooldown. Polling is briefly paused during manual commands.
- Added an ATMA flow that sends `ATH1`, starts `ATMA`, pauses PID polling, sends a stop character, then restores `ATH0` before resuming polling.
- Simulator mode records an explicitly marked SIM-only refusal instead of transmitting commands to a real adapter.
- Updated README and release notes and added/updated static verification scripts.

## Guardrails checked in source

- Bluetooth SPP and Wi-Fi TCP transport-opening code was not changed.
- The four initialization commands remain in the same order: `ATZ` → `ATE0` → `ATL0` → `ATSP2`.
- `MIN_INTER_COMMAND_DELAY_MS = 50L` remains unchanged.
- Existing Mode 01 / Mode 22 decoders, dashboard profile schemas, Graphs implementation, voltage alerts, DTC export, and CSV logger were not changed.

## Static validation

- Phase 9 terminal static checks: **16/16 passed**.
- Repository hygiene checks: **27/27 passed**.
- Phase 2 transport / initialization checks: **26/26 passed**.
- Phase 8 graph checks: **48/48 passed**.
- Additional existing static scripts were run; these checks are source-level checks, not an Android compiler or device test.

## Not yet verified

- Android Gradle build and Kotlin unit-test execution were not run because this source archive does not contain the Gradle wrapper launch scripts/JAR and no system Gradle executable is available in this environment.
- The five-tab layout has not been rendered on a physical phone in portrait and landscape.
- ATMA behavior, adapter-specific monitor support, stop-character behavior, and real VPW frame capture have not been tested on the user's ELM327 / GM P01 bench setup.

**Important:** ATMA captures what the connected adapter and its firmware report; it is not a logic analyzer and cannot guarantee capture of every electrical bus event. Test monitor start/stop on the bench before relying on it during vehicle operation.
