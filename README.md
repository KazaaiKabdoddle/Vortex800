<p align="center">
  <img src="Vortex800.png" alt="Vortex800 — OBD-II Diagnostic Power at Your Fingertips" width="800">
</p>

## Screenshots

| Dashboard (Vortex Crimson) | Connection (BT / Wi-Fi / USB) | DTCs, Freeze Frame & VIN |
| :---: | :---: | :---: |
| ![Dashboard](docs/screenshots/1_dashboard_crimson.png) | ![Link](docs/screenshots/2_link_connections.png) | ![DTCs](docs/screenshots/3_dtc_freeze_frame.png) |

| Live Multi-Channel Graphs | J1850 VPW Raw Hex Terminal |
| :---: | :---: |
| ![Graphs](docs/screenshots/4_live_graphs.png) | ![Terminal](docs/screenshots/5_j1850_terminal.png) |

Everyhing i do here is to leave this cold world i lose myself in my work sorry for being me im just real.
Built for personal use because you shouldn't have to pay big tech companies or monthly subscriptions just to read live telemetry, graph sensors, and diagnose your own truck. Free and open-source for everyone.

# Vortex800

**Vortex800 v1.1.0** is an Android OBD-II diagnostic dashboard for **GM vehicles from model years 1996–2007 that use SAE J1850 VPW / GM Class 2**. Its primary development and validation target is the **2000 Chevrolet Silverado 1500 GMT800, 5.3L V8 (LM7), GM P01 PCM**. It is not a CAN-bus or multi-protocol universal scanner.

Vortex800 is built with Kotlin, Jetpack Compose, Material 3, Coroutines/Flow, Preferences DataStore, Android TextToSpeech, and `com.github.eltonvs:kotlin-obd-api`. The application ID is `com.vortex800.dash`.

> **Hardware-validation note:** Source checks, parser tests, and a successful app build do not prove that a given vehicle, adapter, or GM calibration supports a particular PID. Only actual SAE J1850 VPW responses can establish hardware support. Unsupported, missing, malformed, or stale values must remain **No data** or an explicit diagnostic status; they are never fabricated.

## Supported vehicles and model years

**The supported model-year range is 1996–2007 only, and the vehicle must use SAE J1850 VPW (GM Class 2).** The model year by itself is not sufficient to establish compatibility: confirm the diagnostic protocol on the actual vehicle. The VPW data circuit is on DLC pin 2; CAN vehicles using the ISO 15765-4 bus are not supported by this app's `ATSP2` initialization.

| Model year(s) | Vehicle group | Application support |
|---|---|---|
| **1999, 2000, 2001, 2002** | **Primary target:** GMT800 Chevrolet Silverado / GMC Sierra / Chevrolet Tahoe / Suburban / GMC Yukon / Cadillac Escalade / Chevrolet Avalanche with 4.8L, 5.3L LM7, 6.0L, or 8.1L engines and GM P01 PCM | Full implemented Mode 01 live-data feature set; stored/pending/permanent DTC queries using Modes `03` / `07` / `0A`; GM Mode 22 P01 enhanced PID requests where the specific OS/calibration supports them. The 2000 Silverado 1500 5.3L LM7 is the principal target. |
| **2003, 2004, 2005, 2006, 2007 (Classic)** | GMT800 old-body-style trucks and SUVs using non-CAN SAE J1850 VPW, commonly GM P59 PCM applications | Implemented Mode 01 live data and DTC queries. GM Mode 22 DID availability and interpretation vary by PCM OS and calibration; do not assume P01 DID coverage applies to a P59. |
| **1996, 1997, 1998, 1999, 2000, 2001, 2002, 2003, 2004, 2005, 2006, 2007** | Other GM cars, trucks, and vans **only when equipped with SAE J1850 VPW / GM Class 2** (DLC pin 2 active; pre-CAN VPW bus) | Standard implemented Mode 01 gauges, live telemetry graphs, trip CSV logging, voltage-range alerts, and Modes `03` / `07` / `0A` DTC queries. Vehicle-specific PID availability still depends on the PCM. |

**Not supported:** 2007+ new-body-style GMT900 trucks/SUVs using CAN, and 2008+ CAN-bus vehicles using ISO 15765-4. Those vehicles do not use the app's explicit `ATSP2` SAE J1850 VPW protocol setup. Also outside the supported scope are GM vehicles using SAE J1850 PWM, ISO 9141, KWP2000, CAN, or another protocol instead of VPW.

For a 2007 vehicle, distinguish a **GMT800 Classic VPW** model from a **GMT900 new-body-style CAN** model. Verify the bus/protocol and adapter support before relying on the app. The 1999–2002 P01 Mode 22 examples are not a blanket promise of enhanced-data support on all vehicles in the table.

## Project and build profile

| Item | Target / value |
|---|---|
| Primary target | 2000 Chevrolet Silverado 1500 GMT800 |
| Engine | 5.3L V8, LM7 / Vortec 5300 |
| Transmission | 4L60E automatic on the primary target (verify the specific vehicle's RPO/equipment) |
| PCM | GM P01 primary target; GM P59 on applicable 2003–2007 Classic vehicles |
| Supported protocol | SAE J1850 VPW / GM Class 2 only |
| Android application ID | `com.vortex800.dash` |
| Version | `1.1.0` (`versionCode 5`) |
| Minimum Android | API 26 / Android 8.0 |
| Compile / target SDK | 37 / 36 |
| Java compatibility | 17 |
| Build toolchain | AGP 9.3.1, Kotlin 2.4.21, requested Gradle Wrapper 9.9.4 (KGP compatibility caveat below) |

## Features through Phase 11

### Phases 1–2 — App foundation, transport, and OBD repository

- Kotlin/Jetpack Compose Android app with serializable dashboard profiles, widget models, theme presets, and persistent settings.
- Classic Bluetooth SPP and Wi-Fi TCP adapter transports, adapter selection, connection state, bounded reconnect controls, and explicit Simulator Mode.
- One repository `StateFlow` per sensor and active-widget PID scheduling.
- Explicit SAE J1850 VPW setup in the required order: `ATZ` → `ATE0` → `ATL0` → `ATSP2`. No CAN or automatic-protocol fallback is added to that handshake.
- Serialized command execution with a minimum 50 ms completion-to-next-command cooldown.
- Standard Mode 01 PID decoding with response-to-request, payload-length, and data-quality validation for implemented readings such as RPM, speed, coolant temperature, TPS, MAF, fuel trims, and voltage.
- Missing, unsupported, stale, malformed, or invalid replies are distinguished from valid numeric measurements. Simulator values are explicitly labelled synthetic.

### Phases 3–6 — Custom dashboard, diagnostics, profiles, and polish

- Four dashboard gauge styles: analog dial, digital number, segmented progress bar, and sparkline.
- Drag, resize, add, remove, and configure widgets, with independent Portrait and Landscape layouts.
- Five theme presets, custom HSV/hex color editing, saved dashboard profiles, JSON import/export, and snap-to-grid editing.
- Per-widget display units for MPH/km/h and °F/°C. Display conversion does not rewrite the native repository value used by CSV or threshold logic.
- DTC Diagnostics interface with explicit confirmation before any code-clear action.
- Smooth gauge needle motion, high-contrast adaptive launcher icons, and edge-to-edge / system-bar inset handling.
- Explicit desk-only Simulator Mode for UI testing; it is not a live-vehicle data source.

### Phase 4 and diagnostic hardening — GM data, DTCs, and data quality

- Standard Mode 01 live readings, including corrected fuel-trim mapping: `0106` STFT Bank 1, `0107` LTFT Bank 1, `0108` STFT Bank 2, and `0109` LTFT Bank 2. MAF uses PID `0110`; throttle position uses `0111`.
- Selected GM-enhanced Mode 22 P01 requests with documented candidate definitions for ignition voltage, knock retard, total current-window misfires, and manual per-cylinder current counters. Enhanced DID support remains **PCM OS/calibration-dependent and not claimed as hardware-verified** without a matching raw PCM response.
- Manual GM misfire scans are separate from ordinary live polling; unavailable or invalid counters are not displayed as zero. Mode 06 remains un-decoded unless a verified P01 test-ID/component definition is available.
- Stored/confirmed DTCs (Mode `03`), pending DTCs (Mode `07`), and permanent DTCs (Mode `0A`) are queried and shown separately. Positive empty results, unsupported replies, no-data replies, malformed replies, and communication errors remain distinct.
- P0300–P0308 descriptions are supported by the DTC decoder; unknown codes remain visible with an unavailable-description message rather than being suppressed.
- **Save Detections** exports a timestamped human-readable `.txt` DTC report with Mode `03` / `07` / `0A` results, query statuses, descriptions, raw replies, connection context, and manual GM misfire results (or `Not run`). Code clearing is never automatic.
- Diagnostic readings retain status, source, last-success time, raw response, and error context where available. Stale or malformed data is not promoted to a new valid measurement.

### Phase 4 and Phase 7 — CSV trip recording and threshold alerts

- Start/stop trip recording and export/share a timestamped CSV file.
- The CSV preserves leading ISO timestamp, monotonic elapsed time, and sensor columns, and includes validity/status, source, freshness, raw response, and error context where available. Essential telemetry capture is not limited to dashboard-visible widgets.
- CSV rows use **No data** for missing/invalid readings instead of a fabricated zero. Stored/pending/permanent DTC and manual misfire scan details are included where captured.
- Android TextToSpeech warnings, tone fallback, mute control, and per-PID cooldown.
- Optional low and high widget warning thresholds. The default Control Module Voltage widget warns at **11.8 V low** and **15.0 V high**; ordinary **13.8–14.5 V** charging voltage lies between those limits and does not trigger either voltage warning. Spoken voltage alerts identify whether voltage is low or high.
- The Digital Number gauge places the `ALERT` badge in its header so it does not cover the bottom-right `MAX` value.

### Phase 7 — Smart Wi-Fi TCP selector

- Detects the active Wi-Fi network's IPv4 gateway/subnet through Android network information when available. The gateway is shown as a **candidate adapter host**, not assumed to be the dongle.
- Adapter presets for ELM327/vLinker, OBDLink MX, Vgate iCar, and the alternate `192.168.1.10` subnet.
- Custom IP/hostname and manual TCP port remain available.
- **Refresh Wi-Fi** re-reads the active Wi-Fi gateway after changing networks.
- Automatic TCP reachability probe in the order `35000`, `23`, `2000`, `8080`, with a short per-port timeout. A successful TCP connect proves only that a listener accepted TCP; the unchanged adapter initialization sequence must still confirm that it is an OBD adapter speaking the expected protocol.

### Phase 8 — Dedicated Live Telemetry Graphs tab

- Fourth bottom-navigation destination: **Graphs**.
- Select **1–4 simultaneous channels** from RPM, Speed, Coolant Temp, Voltage, STFT B1, LTFT B1, STFT B2, LTFT B2, MAF, Throttle, Knock Retard, and Misfires.
- **Stacked mode**: independent Canvas chart card per channel, independent Y-axis auto-scaling, live readout/status, and session Min / Avg / Max statistics.
- **Overlay mode**: normalized 0–100% comparison plot with color-coded channels and legend.
- `30s`, `60s`, `3m`, and `5m` time windows, timestamped bounded five-minute history, Pause / Live, paused-history scrubbing, and Clear History.
- Uses the existing repository sensor `StateFlow`s and active-PID selection API; it does not create a second OBD transport or polling engine. Only valid finite readings with a real source are plotted; absent/unsupported values do not become zero.
- Reuses active theme colors and the existing per-widget speed/temperature display-unit preferences.

### Phase 9 — Built-In J1850 VPW Terminal / Raw Sniffer

- Fifth bottom-navigation tab, **Terminal**, sized to share a single row with Dashboard, Connection, DTCs, and Graphs.
- Raw AT / OBD command input routed through `ObdRepository`'s existing serialized command mutex and minimum 50 ms cooldown. The terminal requests a brief polling pause while commands execute.
- GM P01 quick probes: `ATRV`, `0100`, `0120`, `ATSH 6C 10 F1`, `22 19 40 01`, `22 11 5C 01`, and `ATSH 68 6A F1`.
- Thread-safe circular capture capped at 500 TX/RX frames, timestamped `HH:mm:ss.SSS`, with BT/WIFI/SIM source tags and header context. Background polling traffic is opt-in; manual-only capture is the default.
- **Start Bus Monitor (ATMA)** enables `ATH1`, pauses routine polling, captures adapter-reported frames, and restores `ATH0` after a stop character is sent. Bus-monitor availability depends on adapter firmware and the adapter's monitor-mode implementation.
- **Clear** and **Save Capture (.txt)** actions use Android's document picker and a timestamped `Vortex800_VPW_Capture_YYYYMMDD_HHMM.txt` filename. Simulator mode does not transmit raw commands to hardware.

### Phase 10 — USB OTG Serial Adapter Transport

- Adds `usb-serial-for-android` 3.8.0 and optional Android USB-host feature support, with a device filter for FTDI (`0403`), CH340 (`1A86`), CP210x (`10C4`), and PL2303 (`067B`) chip families.
- The Connection / Link screen can refresh supported USB serial devices and shows device name, VID/PID, and chip-family label. Baud choices are `115200` (default), `38400`, `500000`, and `9600`.
- Requests USB runtime permission through Android's USB permission prompt, opens the first serial port, configures 8-N-1, and asserts DTR/RTS. Port reads/writes are adapted to ordinary blocking streams used by the same existing `ObdDeviceConnection` pipeline.
- USB terminal capture source is tagged `[USB]`. Bluetooth SPP and Wi-Fi TCP implementations remain separate and unchanged; the repository still performs the same `ATZ` → `ATE0` → `ATL0` → `ATSP2` handshake and retains the 50 ms serialized command cooldown.
- USB hardware behavior depends on the adapter's USB-to-serial chipset, cable/OTG support, firmware, and actual VPW capability. Successful USB enumeration does not prove the adapter or PCM responds correctly.


### Phase 11 — Saved Trip CSV Session Replay

- Load a previously exported Vortex800 `.csv` trip log from the Dashboard header or Graphs toolbar using Android's document picker.
- Replays both full diagnostic CSV exports and legacy PID-column CSVs. Supported fields include RPM, speed, coolant temperature, voltage, both banks of fuel trims, MAF, throttle, MAP, intake-air and oil temperatures, barometric pressure, misfire count, O2 B1S1/B2S1 voltage, commanded EGR, EGR error, and knock retard.
- Numeric cells become `VALID` `REPLAY` readings. Blank, `No data`, non-numeric, and non-finite cells remain unavailable; the replay parser never invents a replacement measurement.
- Shared REPLAY transport bar on Dashboard and Graphs provides Play/Pause, single-frame stepping, timeline scrubbing, 1x/2x/5x/10x speed, elapsed/total time, filename, and Exit Replay.
- Replay frame timing follows `Elapsed_Sec` deltas adjusted by playback speed. Graphs rebuilds its sample history through the current frame and includes a **Full Log** window option.
- The selected CSV is copied into app-private storage and restored on the next app launch. Exit Replay removes the saved replay session. Loading replay disconnects live OBD/simulator activity and prevents a new live connection or Simulator Mode from colliding with replay data.
- Replay uses the existing repository sensor StateFlows; Bluetooth SPP, Wi-Fi TCP, USB OTG Serial, the VPW initialization handshake, command cooldown, Mode 01/22 decoding, Terminal capture, and live CSV output schema are not changed by the replay parser.

## Hardware requirements

- Android 8.0 / API 26 or newer.
- A Bluetooth SPP, Wi-Fi TCP, or USB OTG serial adapter that **actually supports SAE J1850 VPW / GM Class 2**. A CAN-only adapter or a generic ELM adapter without VPW support is not suitable.
- Vehicle diagnostic connector power/ground and the SAE J1850 VPW data circuit on pin 2.
- On Wi-Fi adapters, use a supported host/port combination. Auto-port detection is a reachability probe, not proof of protocol support. On USB adapters, use a data-capable USB-C OTG cable and a supported USB-to-serial chipset.

### `CIG LTR` / `CIGAR` 15 A fuse tip

If the adapter has no power at the diagnostic connector, check the truck's fuse-block legend and owner's manual before troubleshooting the app. 2000 Silverado electrical-center listings identify a **15 A `CIGAR` fuse (#47 in the referenced layout) for the data-link connector/cigar lighter circuit**; labels and layouts can vary by equipment. Confirm the label and position on your specific truck. Replace a failed fuse only with the specified amperage—**never fit a higher-rated fuse**.

References: [2000 Silverado electrical-center fuse application](https://gm.saturn.team/Chevrolet/Chevy_C_Silverado___2WD/2000/10/9/956/62019) · [2000 Chevrolet Silverado owner's manual](https://assets.gm.com/manuals/chevrolet/2000_chevrolet_silverado_owners.pdf).

## Build and install

### Prerequisites

- Android Studio with Android SDK Platform 37 installed.
- JDK 17 (the JDK bundled with a compatible Android Studio installation is suitable when configured for Gradle).
- Network access for the first Gradle distribution and dependency download.
- The **official Gradle Wrapper files** in the repository root: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, and `gradle/wrapper/gradle-wrapper.properties`.

This source handoff includes `gradle/wrapper/gradle-wrapper.properties` configured for **Gradle 9.9.4**, but does not include the wrapper launch scripts or `gradle-wrapper.jar`. Generate the authentic wrapper locally using an installed Gradle 9.9.4 distribution or Android Studio's configured Gradle installation; do not create a placeholder JAR:

> **Toolchain compatibility caveat:** The project pins Kotlin Gradle Plugin (KGP) **2.4.21** in `libs.versions.toml`, which is intentionally unchanged by this request. Kotlin's published compatibility table lists KGP 2.4.20–2.4.21 as fully supported through **Gradle 9.7.0**; the requested Gradle 9.9.4 is outside that documented fully supported range. AGP 9.3.1's minimum Gradle requirement is satisfied by 9.9.4, but the KGP range remains the limiting factor. A full Gradle sync/build is required to learn whether this exact combination works in this project. If it fails, a separately authorized Kotlin plugin/toolchain compatibility update may be required; this change deliberately does not alter `libs.versions.toml`.

```bash
gradle wrapper --gradle-version 9.9.4 --distribution-type bin
```

Commit the three generated wrapper components, including the official JAR, alongside the existing wrapper properties. The `.gitignore` explicitly permits the wrapper JAR and properties to be tracked.

### Command-line build

Run from the repository root (the directory containing `settings.gradle.kts`).

**Windows PowerShell**

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
```

**macOS / Linux**

```bash
chmod +x ./gradlew
./gradlew assembleDebug
./gradlew test
```

The debug APK is normally written to `app/build/outputs/apk/debug/app-debug.apk`. Build outputs are ignored by Git. For a release, create and protect your own signing key, build/sign using Android Studio or your controlled release process, and attach the signed APK to the GitHub Release. Do not commit keystores, signing passwords, `keystore.properties`, or local SDK configuration.

### Android Studio

1. Generate/commit the official wrapper files above.
2. Open the `Vortex800` project root (the folder containing `settings.gradle.kts`) in Android Studio.
3. Install Android SDK Platform 37 if prompted and select JDK 17 for Gradle.
4. Sync the project, then run the `app` configuration on a device or use **Build > Make Project**.
5. Run unit tests, inspect build output, install the APK, and perform the live hardware checklist before tagging/publishing `v1.1.0`.

## Static verification

Run the repository's source-level checks from the project root. Each check is a static regression guard, not a substitute for the complete Android build or real adapter/vehicle verification:

```bash
for script in scripts/verify_*.py; do python "$script" || exit 1; done
```

The Phase 8 graph verifier checks the auto-mirrored `Icons.AutoMirrored.Rounded.ShowChart` import and use. The repository-hygiene verifier checks the configured Gradle 9.9.4 wrapper-generation command. The application JUnit unit tests were not modified.

See [`docs/DIAGNOSTIC_ACCURACY_CHANGE_REPORT.md`](docs/DIAGNOSTIC_ACCURACY_CHANGE_REPORT.md), [`docs/PHASE8_GRAPHS_CHANGE_REPORT.md`](docs/PHASE8_GRAPHS_CHANGE_REPORT.md), [`docs/HARDWARE_VALIDATION_v1.0.0.md`](docs/HARDWARE_VALIDATION_v1.0.0.md), and [`docs/history/`](docs/history/README.md) for implementation history and the live validation checklist.

## Safety and data interpretation

- Set the parking brake and perform connection setup / diagnostic checks while parked. Do not operate the app while driving.
- Simulator Mode is synthetic and must never be represented as live vehicle data.
- A Mode 22 DID is a request candidate, not proof that a particular PCM/OSID responds. GM-enhanced availability varies by controller and calibration. Current P01 definition candidates include ignition voltage `0x1141` (`A / 10` volts), knock retard `0x11A6` (`A × 22.5 / 256` degrees), current-window total misfires `0x1200`, and cylinder counters `0x1206`, `0x1205`, `0x1207`, `0x1208`, `0x11EA`–`0x11ED`; physical support must be established from raw responses. Mode 06 remains undecoded without verified P01 test/component identifiers.
- Read and preserve DTCs and relevant data before clearing codes. Clearing requires a separate explicit confirmation.
- For voltage validation, compare the app result with the adapter's `ATRV` response and an independent meter/known-good scan tool. Vehicle charging voltage varies with temperature, load, battery state, and charging-system control strategy; the configured alert limits are dashboard warnings, not a substitute for diagnosis.
- A detected Wi-Fi gateway or an open TCP port does not prove the adapter is a functional ELM327/VPW endpoint.

## Repository hygiene and history

`.gitignore` excludes Android/Gradle outputs, IDE files, machine-specific SDK configuration, local exports, and signing secrets. Official Gradle Wrapper files should be committed so clean clones use the configured Gradle distribution. The wrapper launcher scripts/JAR are not included in this source handoff and must be generated with the official Gradle Wrapper task. Previous phase and fix records are preserved under [`docs/history/`](docs/history/README.md); older reports reflect the checks and limitations at the time they were written.

## Acknowledgments

Vortex800 is made possible in part by the open-source community. We sincerely thank the developers, maintainers, and contributors whose projects, libraries, documentation, and technical resources helped us build this application.

### Open-Source Libraries and Frameworks

- **[Kotlin](https://github.com/JetBrains/kotlin)** — The programming language used to develop Vortex800.
- **[AndroidX and Jetpack Compose](https://github.com/androidx/androidx)** — Android libraries and UI tools used to build the dashboard, live graphs, diagnostics, connection screens, and terminal interface.
- **[Material Components for Android](https://github.com/material-components/material-components-android)** — Material Design components and resources. Listed as a related resource; direct dependency status should be verified.
- **[Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines)** — Asynchronous processing and coroutine-based operations.
- **[Kotlin Serialization](https://github.com/Kotlin/kotlinx.serialization)** — Serialization support for structured data and saved configurations.
- **[Android Preferences DataStore](https://developer.android.com/topic/libraries/architecture/datastore)** — Persistent storage for application preferences.
- **[kotlin-obd-api](https://github.com/eltonvs/kotlin-obd-api)** — An open-source OBD-II library used in Vortex800's diagnostic communication implementation.
- **[usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)** — An open-source USB serial communication library used to support compatible USB serial adapters.
- **[JUnit 4](https://github.com/junit-team/junit4)** — The testing framework used for automated tests.

### Automotive Diagnostics and Technical References

We acknowledge the publicly available technical documentation and automotive diagnostic resources that informed our work on older GM vehicles.

- **[SAE International](https://www.sae.org/)** — Automotive engineering standards and technical publications.
- **[Android Developers](https://developer.android.com/)** — Official Android development documentation.
- **[Chevrolet Owner Center](https://www.chevrolet.com/support/vehicle/manuals-guides)** — Chevrolet owner's manuals and vehicle documentation.
- **[GM Service Information](https://www.acdelcotds.com/)** — Official GM service information resources, where available.
- **[OBD Solutions](https://www.obdsol.com/)** — Public technical resources related to OBD-II communications and diagnostic interfaces.

These resources helped guide our research into SAE J1850 VPW / GM Class 2 communications, standard OBD-II modes and PIDs, diagnostic trouble codes, and GM powertrain control modules.

Specific diagnostic definitions and enhanced GM data support must be verified against the relevant PCM operating system, calibration, and actual vehicle responses.

### Hands-On Testing

Vortex800's primary development and validation target is the **2000-2007 Chevrolet Silverado 1500 GMT800 with the 5.3L LM7 V8 and GM P01 PCM**.

The application combines independent development, open-source software, automotive diagnostic research, and hands-on testing. Compilation and software tests alone do not establish compatibility with every vehicle, PCM calibration, or adapter.

### Community and Contributors

Thank you to the open-source developers, automotive enthusiasts, independent developers, diagnostic researchers, and community members who share their knowledge and help make independent automotive software possible.

Vortex800 is an independent project. Unless explicitly stated otherwise, the projects and organizations acknowledged here are not affiliated with, endorsed by, or responsible for Vortex800.

Third-party projects retain their respective licenses and copyrights. Please consult their original repositories and license files for applicable terms.