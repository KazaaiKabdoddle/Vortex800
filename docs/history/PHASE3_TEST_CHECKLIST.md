# Vortex800 — Phase 3 Manual Verification Checklist

This checklist separates source-level checks from build, phone, adapter, and PCM validation. Do not test while driving; use a parked vehicle or the bench PCM.

## A. Build and first launch

- [ ] Open the `Vortex800` directory in Android Studio and sync the configured Gradle/Android SDK versions.
- [ ] Build `app` and run the unit-test task. If the project does not have a generated Gradle wrapper on your machine, use Android Studio's configured Gradle or generate the wrapper locally.
- [ ] Confirm the installed package is `com.vortex800.dash`, display name is `Vortex800`, and version is `0.3.0-phase3`.
- [ ] Launch disconnected. No fake live PCM values should appear.
- [ ] Confirm the default theme is **2000 Silverado VFD Teal/Green** with accent `#00E5A8`.

## B. Simulator / individual gauges

- [ ] Turn on the top-bar Simulator switch; verify the UI labels it as a simulation rather than vehicle data.
- [ ] Observe RPM, speed, coolant, voltage, fuel trim and MAF updates using different gauge styles.
- [ ] Confirm the digital gauge's MIN/MAX values update and the sparkline plots only the most recent 60 valid samples.
- [ ] Set a warning threshold below a simulated value and confirm its panel flashes red; disable red alert and verify it stops.
- [ ] Turn Simulator Mode off and confirm readings return to waiting/no-data rather than remaining falsely live.
- [ ] Verify a bench PCM's missing/unsupported responses display `No data`, never simulated values.

## C. Drive Mode / Edit Mode canvas

- [ ] In Drive Mode, verify panels do not move and the screen stays awake while Dashboard is active.
- [ ] Enter Edit Mode and verify the subtle grid, panel outline, MOVE handle, gear button and resize corner appear.
- [ ] Drag a panel to a new location and verify its position remains after leaving Edit Mode or navigating away and back.
- [ ] Drag the lower-right corner to resize a panel; verify minimum dimensions and canvas boundaries remain usable.
- [ ] Toggle Snap to Grid on and off and repeat movement/resizing.
- [ ] Tap Add Panel and choose multiple PIDs, including one fuel trim and one temperature PID. Confirm the new panels subscribe to their assigned PID.
- [ ] Edit a panel's PID and each of the four gauge styles. Delete a panel and confirm the layout updates.
- [ ] Set a threshold, toggle Flash Red, toggle Use Global Theme, edit hex values, and test the HSV sliders for accent/background/text colors.

## D. Themes, saved profiles, and JSON files

- [ ] Apply all five presets: Silverado Teal/Green, Amber Night, Midnight Carbon, Daylight High-Contrast, and Custom.
- [ ] Confirm Custom changes the global accent/background/text, status bar, navigation bar, and any panels using global colors.
- [ ] Save a copy under a new profile name, switch between layouts, force-stop/relaunch, and confirm the active profile and geometry persist.
- [ ] Export a profile through Android's document picker. Inspect the resulting JSON and confirm it contains layout/theme data, not sensor readings.
- [ ] Import that JSON and confirm it becomes a new active saved profile.
- [ ] Try invalid JSON and confirm the app displays an error message rather than crashing.

## E. Connection and DTC diagnostics

- [ ] On Android 12+, load paired Bluetooth devices and confirm runtime permission prompts appear when needed.
- [ ] Connect to the ELM327/VLinker over Classic Bluetooth SPP or the Wi-Fi TCP adapter. Confirm connection status reports initialization and then connected.
- [ ] Verify raw adapter traffic confirms the commands remain strictly ordered: `ATZ`, `ATE0`, `ATL0`, then `ATSP2`/J1850 VPW selected through the library's `SelectProtocolCommand` representation.
- [ ] Confirm the 50 ms command cooldown remains in effect and only PIDs represented by the active dashboard widgets are polled.
- [ ] Open DTC Diagnostics and read codes from the real PCM. Compare results with another diagnostic tool when available.
- [ ] Confirm clear-code action requires confirmation, warns about readiness status, and performs no DTC command in Simulator Mode.
- [ ] Disconnect the adapter and verify the app remains responsive and reports the connection state/error cleanly.

## Verification result record

- Android Studio / Gradle version: __________________________
- Device / Android version: ________________________________
- Simulator checks: _______________________________________
- Layout/profile checks: ___________________________________
- Bluetooth or Wi-Fi adapter: ______________________________
- Adapter / PCM test result: _______________________________
- DTC read/clear test result: ______________________________
- Issues / raw logs: ______________________________________
