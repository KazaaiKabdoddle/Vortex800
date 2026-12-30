# Vortex800 v1.0.0 — Release Notes (Feature Set Through Phase 11)

Vortex800 is an Android OBD-II dashboard and diagnostic utility for **1996–2007 GM vehicles equipped with SAE J1850 VPW / GM Class 2**. The primary target is the 2000 Chevrolet Silverado 1500 GMT800, 5.3L LM7 V8 with GM P01 PCM. This is a VPW-specific application, not a universal OBD-II scanner.

## Supported model years and vehicles

| Model year(s) | Supported application group | Coverage summary |
|---|---|---|
| **1999, 2000, 2001, 2002** | Primary target: GMT800 Silverado / Sierra / Tahoe / Suburban / Yukon / Escalade / Avalanche, 4.8L / 5.3L LM7 / 6.0L / 8.1L, GM P01 PCM | Implemented Mode 01 live data, Mode `03` / `07` / `0A` DTC queries, and calibration-dependent GM Mode 22 P01 enhanced PID candidates. |
| **2003, 2004, 2005, 2006, 2007 (Classic)** | GMT800 old-body-style non-CAN trucks and SUVs, commonly GM P59 PCM | Implemented Mode 01 live data and DTC queries. Mode 22 DID availability varies by calibration. |
| **1996, 1997, 1998, 1999, 2000, 2001, 2002, 2003, 2004, 2005, 2006, 2007** | Other GM cars, trucks, and vans only when using SAE J1850 VPW (GM Class 2, DLC pin 2 active) | Standard implemented Mode 01 gauges, live graphs, CSV logging, voltage-range alerts, and Mode `03` / `07` / `0A` DTC queries, subject to PCM support. |

**Compatibility boundary:** Only model years **1996–2007** with SAE J1850 VPW are in scope. A vehicle's model year/name does not prove the protocol; confirm VPW on the actual vehicle. The 2007 new-body-style GMT900 platform uses CAN and is not supported by the app's `ATSP2` VPW handshake. 2008+ CAN / ISO 15765-4 vehicles are not supported. SAE J1850 PWM, ISO 9141, KWP2000, and other non-VPW protocols are also outside scope.

## Highlights — Phases 1–11

### Core app, adapter connectivity, and live data

- Kotlin / Jetpack Compose Android application with serializable dashboard profiles, persisted preferences, five theme presets, and custom HSV/hex theme colors.
- Classic Bluetooth SPP and Wi-Fi TCP adapter transports, connection status, bounded reconnect controls, and explicitly labelled Simulator Mode.
- Active sensor `StateFlow`s and scheduled PID collection through the existing repository. The SAE J1850 VPW initialization sequence is explicit: `ATZ` → `ATE0` → `ATL0` → `ATSP2`; no CAN/autodetect fallback is added to the handshake.
- Serialized adapter commands with a minimum 50 ms completion-to-next-command cooldown.
- Mode 01 decoding with strict response matching/length validation for implemented PIDs including RPM, speed, coolant temperature, TPS, MAF, fuel trims, and voltage. Correct fuel-trim mapping is `0106` STFT B1, `0107` LTFT B1, `0108` STFT B2, and `0109` LTFT B2.

### Custom dashboard and layout

- Drag/resize dashboard widgets with Analog Dial, Digital Number, Progress Bar, and Sparkline gauge styles.
- Separate Portrait and Landscape widget geometry, snap-to-grid editing, saved profiles, and JSON profile import/export.
- Five built-in themes plus custom accent/background/text color editing.
- Per-widget MPH/km/h and °F/°C display preferences; logging and alert evaluation continue to use native repository readings.
- Updated adaptive tachometer/V8 launcher icon and edge-to-edge system-bar handling.

### Dedicated Live Telemetry Graphs tab (Phase 8)

- A fourth bottom tab, **Graphs**, using the existing repository sensor StateFlows rather than a separate OBD or transport implementation.
- Up to **1–4 simultaneous channels** selected from RPM, Speed, Coolant Temp, Voltage, STFT/LTFT Bank 1, STFT/LTFT Bank 2, MAF, Throttle, Knock Retard, and Misfires.
- **Stacked** independent Canvas charts with channel-specific Y-axis autoscaling, current reading/status, and Min / Avg / Max statistics.
- **Overlay** normalized 0–100% chart with color-coded lines and a legend for correlation comparison.
- `30s`, `60s`, `3m`, and `5m` viewing windows; five-minute timestamped history; Pause / Live; paused-history scrubbing; Clear History.
- Active theme colors and the app's existing speed/temperature unit preferences are reused. Only valid finite readings with a real source are plotted; missing/unsupported values are not converted to zero.

### Smart Wi-Fi TCP selector (Phase 7)

- Active Wi-Fi gateway/subnet candidate discovery and a **Refresh Wi-Fi** action.
- Presets for ELM327/vLinker Wi-Fi, OBDLink MX Wi-Fi, Vgate iCar Wi-Fi, and the alternate `192.168.1.10` subnet.
- Custom IP/hostname and manual TCP-port entry.
- Automatic TCP reachability probing in order `35000`, `23`, `2000`, `8080`, with a short timeout per port. A reachable TCP listener is not proof of OBD protocol support; the VPW handshake remains the adapter validation step.

### DTC diagnostics and GM-enhanced data

- Separate stored/confirmed Mode `03`, pending Mode `07`, and permanent Mode `0A` DTC queries with distinct valid, empty, unsupported, no-data, and error handling.
- Two-byte DTC decoding, multiple-code handling, duplicate suppression, P0300–P0308 descriptions, and visibility of unknown raw codes.
- **Save Detections** exports a timestamped `.txt` snapshot with vehicle/connection context, Mode `03` / `07` / `0A` statuses and codes/descriptions, raw replies, and manual GM misfire scan results or `Not run`.
- Manual GM Mode 22 misfire scan for the documented P01 total/current-window and per-cylinder counter candidates. Enhanced availability remains unverified until a real target PCM returns a correctly framed reply. Unsupported or malformed readings are not shown as zero.
- Mode 06 remains un-decoded until exact P01 test-ID/component definitions and units are verified. Transmission-temperature and oil-pressure DIDs without trustworthy target calibration definitions are not treated as supported readings.
- Clearing DTCs remains a separate user-confirmed action; no scan or export clears codes automatically.

### CSV trip recording and voltage/voice alerts

- Start/stop timestamped CSV trip recording and Android Save/Share export.
- ISO timestamp, monotonic elapsed time, sensor columns, validity/status, source, last-success age/time, raw adapter response, and error reason fields where available. Essential telemetry can be captured during a recording even if a sensor gauge is not visible.
- Missing/invalid telemetry is exported as `No data`, not fabricated zero. DTC categories and manual GM misfire details are recorded when queried.
- Optional low/high widget thresholds and flashing alert presentation.
- Default Control Module Voltage limits: **11.8 V low** and **15.0 V high**. Normal 13.8–14.5 V charging lies between those limits.
- Android TextToSpeech voltage warnings distinguish **low** from **high**, with tone fallback, mute control, and per-PID cooldown.
- Digital Number gauge `ALERT` badge sits in the header to avoid overlapping the bottom-right `MAX` readout.


### Saved Trip CSV Replay (Phase 11)

- Load a saved `.csv` trip log from either Dashboard or Graphs. The parser accepts the full diagnostic export and older PID-only logs, including standard Mode 01 values, O2 voltages, EGR values, knock retard, and GM misfire counters where columns exist.
- The REPLAY bar offers Play/Pause, previous/next frame, 1x/2x/5x/10x playback speed, frame timeline scrubbing, elapsed/total duration, filename, and Exit Replay.
- Playback uses the recorded `Elapsed_Sec` intervals. The current frame updates the same repository sensor streams used by dashboard gauges; Graphs contains the replay history through the selected frame and offers a **Full Log** window.
- Valid finite numeric cells are marked as replay readings. Blank cells, `No data`, and invalid numeric values remain unavailable rather than being shown as zero.
- The most recently loaded CSV is stored privately by the app and restored after reopening it. Exit Replay removes that persisted session. Replay stops the active transport/simulator and blocks new live connections while active.
- The replay implementation does not change the live CSV recording format, Bluetooth SPP, Wi-Fi TCP, USB OTG serial, VPW initialization order, 50 ms command cooldown, Mode 01/22 decoders, or Terminal sniffer.

## Hardware requirements

- Android 8.0 / API 26 or newer.
- Bluetooth SPP or Wi-Fi TCP adapter with actual **SAE J1850 VPW / GM Class 2** support. CAN-only adapters are unsuitable for this protocol profile.
- VPW data circuit available on DLC pin 2, with proper DLC power and grounds.
- The target vehicle's actual PCM, operating system, and calibration should be identified before expecting GM-enhanced Mode 22 data.

## Important validation and compatibility notes

- The supported range is restricted to model years 1996–2007 **and** GM SAE J1850 VPW. The 2007 new-body GMT900 and 2008+ CAN-bus vehicles are excluded.
- Mode 01 PID support depends on what the specific PCM reports as supported. Mode 22 DIDs are calibration-dependent. A configured DID or successful adapter command is not proof of PCM support.
- Current GM P01 enhanced DID candidates include ignition voltage `0x1141` (`A / 10` volts), knock retard `0x11A6` (`A × 22.5 / 256` degrees), total current-window misfires `0x1200`, and current cylinder counters `0x1206`, `0x1205`, `0x1207`, `0x1208`, `0x11EA`–`0x11ED`. Their availability on the target vehicle is not claimed without raw PCM validation.
- Mode 06 remains unavailable for P01 misfire interpretation until verified test/component mappings are documented.
- The app's voltage alerts are configurable diagnostic warnings, not a definitive alternator/battery test. Compare voltage with adapter `ATRV`, an independent meter, and operating conditions.
- Simulator Mode is synthetic and must not be reported as vehicle data. Preserve DTCs and logs before intentionally clearing codes.
- Static checks and parser tests do not replace a full Android build, phone UI testing, adapter/bench PCM checks, or actual vehicle validation.

## Maintainer release checklist

- [ ] Generate and commit the official Gradle Wrapper launch scripts/JAR; the source archive includes `gradle-wrapper.properties` but omits `gradlew`, `gradlew.bat`, and `gradle-wrapper.jar`.
- [ ] Confirm the wrapper uses Gradle **9.9.4** and build with JDK 17 / Android SDK Platform 37.
- [ ] Run the full Gradle unit-test task and static verification scripts.
- [ ] Build and install the debug APK; test all five navigation tabs in portrait and landscape.
- [ ] Verify Bluetooth SPP and Wi-Fi TCP connection, then verify the SAE J1850 VPW handshake on a supported adapter.
- [ ] Validate Mode 01 readings and selected Mode 22 responses against captured raw PCM data and a trusted scan tool.
- [ ] Verify DTC Modes `03` / `07` / `0A`, Save Detections export, manual GM misfire scan, graph behavior, voltage alerts, and CSV export on-device.
- [ ] Complete `HARDWARE_VALIDATION_v1.0.0.md` against a supported GM VPW vehicle. Do not represent untested enhanced PIDs as supported.
- [ ] Sign the release APK using a protected signing key. Never commit keystores, signing passwords, `keystore.properties`, or local SDK configuration.

## Build and toolchain compatibility

The wrapper properties are configured for Gradle **9.9.4**. This request deliberately leaves the Kotlin plugin version catalog unchanged at Kotlin Gradle Plugin **2.4.21**. Kotlin's published compatibility table lists KGP 2.4.20–2.4.21 as fully supported through Gradle **9.7.0**, so Gradle 9.9.4 is beyond that documented fully supported range. AGP 9.3.1's minimum Gradle requirement is met, but the overall Kotlin/Gradle combination still requires a full Android Studio sync/build. If it fails, the Kotlin plugin version may need a separate authorized update; no version-catalog change is included here.

After the official Gradle Wrapper files have been generated and committed, run from the repository root:

```bash
./gradlew assembleDebug
./gradlew test
```

On Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
```


## Phase 9 — Built-In J1850 VPW Terminal & Raw Sniffer

- Added a fifth **Terminal** bottom-navigation tab with raw AT/OBD command console and GM P01 quick-probe presets.
- Added a thread-safe, last-500-frame TX/RX capture with `HH:mm:ss.SSS` timestamps, BT/WIFI/SIM source tags, and header context. Background PID traffic is opt-in.
- Manual commands use the repository's serialized command mutex and existing 50 ms inter-command cooldown.
- Added `ATMA` bus monitor start/stop flow (`ATH1` headers, polling pause, stop character, `ATH0` restore) and timestamped text capture export.
- Simulator mode refuses to transmit hardware commands and labels simulator-only console responses.
- Build, phone UI, adapter/PCM, and real bus-monitor validation remain required before release sign-off.
