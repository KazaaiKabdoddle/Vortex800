# Phase 12 — Diagnostics, Auto-Reconnect, and Drive HUD

## Added
- Standard Mode 02 freeze-frame snapshot queries for PIDs `0202`, `0204`, `0205`, `0206`, `0207`, `0208`, `0209`, `020B`, `020C`, and `020D` through the repository's existing serialized raw-command queue.
- Mode 01 `0101` readiness decoding for MIL state, stored DTC count, and supported/complete monitor status.
- Mode 09 `0902` VIN decoding from multi-line/multi-frame ELM replies. Missing or malformed data remains `No data`.
- Freeze-frame, readiness, and VIN data are shown in the DTC Diagnostics screen and appended to Save Detections text reports when captured.
- Auto-reconnect now retries the last transport target five times at four-second intervals and exposes retry progress as a connection status banner. User-initiated disconnect still cancels retrying.
- Dashboard Full-Screen HUD toggle hides the app header/navigation and system bars, with a floating Exit HUD control.
- Stop Recording's CSV dialog includes trip duration, peak RPM, peak coolant temperature, min/max voltage, and maximum absolute fuel trim alongside existing Save/Share actions.

## Guardrails
No edits were made to `ObdConnectionManager.kt`, transport implementations, the required `ATZ` → `ATE0` → `ATL0` → `ATSP2` initialization order, the 50 ms command cooldown, Mode 01/22 live decoders, Graphs, Terminal, or CSV Replay implementation/schema. New diagnostic requests use `ObdRepository`'s existing raw command queue.

## Verification limitation
The parser unit tests and targeted static checks are included. A complete Android Gradle build and hardware test should be run in Android Studio before release; this environment does not have a system Gradle executable and the supplied archive has no Gradle wrapper launcher JAR/scripts.
