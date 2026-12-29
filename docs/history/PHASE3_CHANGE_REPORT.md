# Vortex800 — Phase 3 Change Report

**Project:** Vortex800  
**Package / application ID:** `com.vortex800.dash`  
**Version metadata:** `0.3.0-phase3` / version code `3`  
**Baseline:** Phase 2 source tree from `Vortex800-Phase2.zip`  
**Target:** 2000 Chevrolet Silverado 1500 5.3L V8, SAE J1850 VPW / GM Class 2

## Summary

Phase 3 adds the customizable Compose dashboard, four gauge renderers, drag/resize editing controls, per-panel editor, theme/profile manager, Preferences DataStore persistence, JSON import/export, and a dedicated DTC diagnostics screen. The Phase 2 repository, simulator, adapter transports, and required four-command J1850 VPW initialization were retained.

## Dashboard and gauge components

- `ui/GaugeComponents.kt`
  - **Analog Dial:** Compose Canvas draw arc, tick marks, animated needle, current value, unit, and scale endpoints.
  - **Digital Number:** large value readout with session minimum/maximum peaks.
  - **Progress Bar:** segmented horizontal or vertical rendering selected from panel proportions, range labels, and threshold warning coloring.
  - **Sparkline Graph:** rolling sensor plot limited to the last 60 valid samples with min/max labels.
  - Each panel collects its own `repository.sensorFlow(widget.pidType)` through `collectAsStateWithLifecycle`; the canvas does not collect any sensor flow. Graph history and digital extrema are local to the panel and reset if its PID changes.
  - Thresholds use the selected PID's native unit. When `flashRedAboveThreshold` is enabled and a valid reading exceeds `warningThreshold`, the panel uses a pulsing red alert treatment. Invalid / unavailable readings are not converted to zero.

## Interactive canvas

- `ui/DashboardScreen.kt`
  - Drive Mode keeps panels locked. Edit Mode draws a subtle alignment grid and panel borders, and exposes a MOVE drag handle, settings gear, and bottom-right resize handle.
  - Both movement and resizing use `Modifier.pointerInput` / `detectDragGestures` with screen-bound clamping and optional profile snap-to-grid behavior.
  - The Add Panel action presents the complete `PidType` list before creating a widget. A 40-panel profile limit prevents pathological layouts and oversized DataStore/Compose trees.
  - The active PID signature is keyed on widget IDs and PIDs, not geometry/color. Dragging, resizing, or changing a theme therefore does not restart OBD polling; adding/removing a widget or assigning another PID updates the polling set.

## Editor, themes, and profiles

- `ui/WidgetEditorSheet.kt`
  - Modal bottom sheet for PID and gauge-style assignment, numeric warning threshold, red-alert toggle, global/custom color selection, and deletion with confirmation.
  - Custom accent/background/text colors include a validated hex field and interactive HSV hue, saturation, and brightness sliders.
- `ui/ProfilesSheet.kt`
  - Switch between saved profile layouts and create named copies.
  - Five built-in themes: **2000 Silverado VFD Teal/Green (`#00E5A8`)**, Amber Night, Midnight Carbon, Daylight High-Contrast, and Custom.
  - Custom global accent, background, and text colors update the live Material color scheme.
  - JSON export/import use Android's system document picker. Import validates panel count, unique widget IDs, finite positions, dimension bounds, and finite thresholds, then creates a new active profile.
- `data/DashboardProfileStore.kt`
  - Uses Preferences DataStore to persist the saved profile collection and active profile ID. Writes are debounced in the UI; runtime sensor data is not persisted.
- `model/DashboardProfileCollection.kt`
  - Serializable collection model for saved profiles and selected profile.

## Navigation and diagnostics

- `ui/Vortex800App.kt` now provides Dashboard, Connection, and DTC Diagnostics navigation.
- Drive Mode applies `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`; Edit Mode removes the flag. Status/navigation bars follow the selected background and daylight theme contrast.
- The Connection screen retains paired Classic Bluetooth SPP selection, Android runtime permission flow, Wi-Fi TCP host/port inputs, connection status, and the repository's auto-reconnect setting.
- DTC Diagnostics calls the existing `TroubleCodesCommand` repository path to read stored trouble codes and the existing `ResetTroubleCodesCommand` path only after a confirmation dialog. The DTC buttons are disabled in Simulator Mode and without a real adapter connection.

## Source files changed/added

- Updated `app/src/main/java/com/vortex800/dash/MainActivity.kt` to host the profile-driven app theme.
- Updated `app/build.gradle.kts` and `gradle/libs.versions.toml` for Phase 3 version metadata and direct Compose Foundation/Animation dependencies.
- Added `app/src/main/java/com/vortex800/dash/model/DashboardProfileCollection.kt`.
- Added `app/src/main/java/com/vortex800/dash/data/DashboardProfileStore.kt`.
- Added `app/src/main/java/com/vortex800/dash/ui/ThemeColors.kt`.
- Added `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt`.
- Added `app/src/main/java/com/vortex800/dash/ui/DashboardScreen.kt`.
- Added `app/src/main/java/com/vortex800/dash/ui/WidgetEditorSheet.kt`.
- Added `app/src/main/java/com/vortex800/dash/ui/ProfilesSheet.kt`.
- Replaced `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt` with the navigation host, dashboard toolbar, connection screen, and DTC screen.
- Added `app/src/test/java/com/vortex800/dash/model/DashboardProfileCollectionTest.kt`.
- Added `scripts/verify_phase3.py`; adjusted the Phase 2 static verifier for the Phase 3 navigation/UI naming.

## Verification performed

- `python scripts/verify_phase3.py`: **40/40 static requirement checks passed**.
- `python scripts/verify_phase2.py`: **26/26 Phase 2 regression checks passed**.
- Android manifest and resource XML parsed successfully.
- Gradle version catalog TOML parsed successfully.
- The installed standalone Kotlin parser reported **no Kotlin syntax/“expecting” diagnostics** when scanning all main/test Kotlin files. The invocation did not have Android, Compose, coroutines, serialization, or OBD API artifacts on its classpath; the resulting unresolved-reference diagnostics mean this is not a Kotlin type-check or a successful application compilation.
- ZIP integrity checked after packaging.

## Not verified in this environment

- Full Gradle sync/build, Kotlin/Compose compiler type checking, unit-test execution, APK generation, and runtime performance on a phone were not available because this environment has no Gradle executable, configured Android SDK, or cached Android/Compose dependency classpath.
- Real ELM327/VLinker Bluetooth SPP, Wi-Fi adapter, J1850 VPW bus handshake, PCM response quality, DTC read/clear behavior, and physical-device permission behavior were not tested here.
- The new manual test checklist records how to verify these items. Do not consider the Phase 3 UI/device behavior verified until built and exercised in Android Studio.

## Preserved protocol requirements

No Phase 3 code changes the required order in `ObdRepository.initializeVpWInRequiredOrder()`:

1. `ResetAdapterCommand()`
2. `SetEchoCommand(Switcher.OFF)`
3. `SetLineFeedCommand(Switcher.OFF)`
4. `SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)`

The repository still serializes commands and applies the 50 ms minimum inter-command delay. There is no CAN/autodetect fallback in this handshake. Simulator values remain explicitly tagged and DTC operations are blocked in simulator mode.
