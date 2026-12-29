# Vortex800 Phase 4 — Verification Checklist

## Build and release identity

- [ ] Open the project in Android Studio and sync the Gradle dependencies.
- [ ] Build and install the debug app; confirm package `com.vortex800.dash`, version `1.0.0`, version code `4`.
- [ ] Run the JVM unit tests in Android Studio/Gradle.
- [ ] On first launch, verify the five Phase 3 themes, saved profiles, and existing drag/resize editor remain functional.

## Simulator Mode

- [ ] Explicitly enable Simulator Mode; verify the four added panels produce synthetic values and continue to show the simulator indicator.
- [ ] Add a `TRANS_FLUID_TEMP`, `ENGINE_OIL_PRESSURE`, `KNOCK_RETARD`, and `TOTAL_MISFIRES` panel, then cycle Analog, Digital, Progress Bar, and Sparkline styles.
- [ ] Set a warning threshold below the corresponding synthetic reading and enable **Flash Red Above Threshold**. In Drive Mode, check for speech or a beep fallback; verify a second crossing for the same PID is suppressed for 30 seconds.
- [ ] Mute/unmute alerts while recording that the icon state changes and muting stops active/queued speech.
- [ ] Start `REC`, allow several seconds of simulation sampling, then `STOP`. Save the result through the Android document picker and open the CSV. Confirm `ISO_Timestamp`, `Elapsed_Sec`, active PID columns, and approximately two rows per second.
- [ ] Repeat recording and use **Share**; verify the chooser opens and the attached CSV can be read. Discard a log and verify it cannot be exported afterward. Confirm an unsaved prior log must be exported/discarded before a new recording can start.

## Real adapter and bench PCM

- [ ] With the 2000 Silverado P01 bench PCM powered and a supported ELM-compatible adapter connected, confirm the initialization command order remains `ATZ` → `ATE0` → `ATL0` → `ATSP2`, with no CAN or auto-protocol fallback.
- [ ] Confirm each successive command is serialized and observes the existing minimum 50 ms completion-to-next-command cooldown.
- [ ] Place only one of the new GM sensors on the active dashboard and observe that only that sensor's Mode 22 DID(s) are requested; remove/hide the widget and confirm polling stops for it.
- [ ] Inspect adapter/PCM responses for `22 19 40` first and `22 11 BD` as the configured transmission-temperature fallback. Verify decoded values against raw response bytes.
- [ ] Test oil pressure `22 11 5C`, knock retard `22 11 A6`, and misfire count `22 12 06` / fallback `22 11 EA`. If the PCM returns `NO DATA` or a DID is unsupported on this calibration, the gauge must show **No data**, not a simulated value.
- [ ] Verify an unavailable Mode 22 DID does not crash the app, stop unrelated active PID polling, or bypass the command cooldown.
- [ ] Record a real telemetry trip; confirm the logger captures only actual valid replies and keeps missing data cells blank.
- [ ] Test DTC reading and the confirmation-gated clear flow on a real connection only.

## Known limits / safe expectations

- GM Mode 22 support varies by PCM operating system, calibration, and data identifier. A configured DID is a request candidate, not a guarantee the PCM exposes that value.
- Sensor conversion results should be verified against actual raw bytes and a trusted scan-tool reference before using them for repair decisions.
- This checklist has not been completed on physical hardware by the packaging environment. Do not treat static checks or simulator behavior as proof of real Mode 22 support.
