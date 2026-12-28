# Vortex800

**Vortex800 v1.0.0** is an Android OBD-II dashboard designed around the GM diagnostic architecture in a **2000 Chevrolet Silverado 1500 (GMT800), 5.3L V8 (LM7), with the 4L60E automatic transmission**. The target powertrain uses a GM P01 PCM communicating over **SAE J1850 VPW / GM Class 2**.

Vortex800 is built with Kotlin, Jetpack Compose, Material 3, Coroutines/Flow, Preferences DataStore, Android TextToSpeech, and `com.github.eltonvs:kotlin-obd-api`. The application ID is `com.vortex800.dash`.

> **Release-validation note:** Static checks are source-level regression checks; they do not replace a successful Gradle build, installation of the APK, or verification on the target Silverado and adapter. Complete [`HARDWARE_VALIDATION_v1.0.0.md`](HARDWARE_VALIDATION_v1.0.0.md) before representing the live hardware path as verified. Values that the PCM or adapter does not return should remain **No data**, never a fabricated sensor reading.

## Vehicle and app profile

| Item | Target / value |
|---|---|
| Target vehicle | 2000 Chevrolet Silverado 1500, GMT800 |
| Engine | 5.3L V8, LM7 / Vortec 5300 |
| Transmission | 4L60E automatic (target configuration; verify the truck's equipment/RPO codes) |
| PCM | GM P01 family; support for enhanced data varies by OS/calibration |
| Diagnostic protocol | SAE J1850 VPW / GM Class 2 |
| Android application ID | `com.vortex800.dash` |
| Version | `1.0.0` (`versionCode 4`) |
| Minimum Android | API 26 / Android 8.0 |
| Compile / target SDK | 37 / 36 |
| Java compatibility | 17 |
| Toolchain in version catalog | AGP 9.3.1, Kotlin 2.4.21; Gradle wrapper properties target 9.5.0 |

The target is the specified early-2000s GM VPW truck. Other vehicles and calibrations may use different enhanced Mode 22 support; this is not a claim of universal OEM-specific coverage.

## Features

### Customizable driver dashboard

- Drag, resize, add, and remove dashboard panels in Edit Mode; Drive Mode is optimized for viewing.
- Four gauge types: analog dial, digital number, segmented progress bar, and sparkline with a rolling history.
- **Portrait and Landscape** layouts with independent panel geometry and orientation-specific edits.
- Five theme choices: **Silverado VFD Teal/Green**, **Amber Night**, **Midnight Carbon**, **Daylight High-Contrast**, and **Custom**.
- Global accent, background, and text color editing with HSV controls and hexadecimal color entry.
- Per-panel PID and gauge-style selection, warning thresholds, red alert highlighting, and optional grid snapping.
- Saved dashboard profiles, profile copies, and JSON profile import/export.
- Display-unit switches for **MPH / km/h** and **°F / °C**. Display conversion does not change the native readings stored by the repository, threshold monitor, or CSV logger.
- Adaptive tachometer/V8 launcher icon and status-bar inset handling for edge-to-edge display layouts.

### Diagnostics and live data

- Classic Bluetooth SPP and Wi-Fi TCP adapter connections, with explicit VPW initialization for the target profile.
- Standard **Mode 01** PID decoding and selected GM enhanced **Mode 22** data identifiers, including transmission temperature, engine oil pressure, knock retard, ignition voltage, and total misfires/cylinder counters where supported.
- Stored trouble-code reading using Mode 03 and a confirmation step before a clear request.
- Voltage source fallback through Mode 01 `0142`, GM ignition voltage DID `221141`, and the literal adapter query `ATRV` where available. Unsupported sources are skipped within the connection session after they are identified as unsupported.
- Total-misfire fallback that queries the primary GM DID first, then sums all eight current-cylinder counters only when all eight valid responses are available.
- A serialized command queue with a minimum 50 ms completion-to-next-command cooldown. The target initialization sequence remains reset, echo off, line feed off, and explicit SAE J1850 VPW selection; no CAN/autodetect fallback is added to that handshake.
- Explicit **Simulator Mode** for desk testing. Simulated readings are labelled as simulated and must not be mistaken for live PCM data.

### Trip logging and alerts

- Start/stop trip capture and export/share timestamped CSV logs.
- Android TextToSpeech threshold alerts with a tone fallback, mute control, and per-PID alert cooldown.
- CSV records and threshold checks use original repository readings, not values converted only for display.

## Hardware requirements

- An Android 8.0 / API 26 or newer device.
- An OBD-II adapter and connection method supported by the app: **Classic Bluetooth SPP** or **Wi-Fi TCP**.
- An adapter that supports **SAE J1850 VPW / GM Class 2**, such as a compatible ELM327-based adapter, vLinker, or OBDLink model that explicitly supports this protocol. A CAN-only adapter is not suitable for the target 2000 Silverado.
- The vehicle DLC must have power and ground. For Bluetooth, pair the adapter in Android settings before selecting it in Vortex800. For Wi-Fi, use the adapter's actual host and port.

### `CIG LTR` / `CIGAR` 15 A fuse tip

If the adapter has no power at the diagnostic connector, check the truck's fuse-block legend and owner's manual before troubleshooting the app. 2000 Silverado electrical-center listings identify a **15 A `CIGAR` fuse (#47 in the referenced layout) for the data-link connector/cigar lighter circuit**; labels and layouts can vary by equipment. Confirm the label and position on your specific truck. Replace a failed fuse only with the specified amperage—**never fit a higher-rated fuse**.

References: [2000 Silverado electrical-center fuse application](https://gm.saturn.team/Chevrolet/Chevy_C_Silverado___2WD/2000/10/9/956/62019) · [2000 Chevrolet Silverado owner's manual](https://assets.gm.com/manuals/chevrolet/2000_chevrolet_silverado_owners.pdf).

## Build and install

### Prerequisites

- Android Studio with Android SDK Platform 37 installed.
- JDK 17 (the JDK bundled with a compatible Android Studio installation is suitable when configured for Gradle).
- Network access for the first Gradle distribution and dependency download.
- The **official Gradle Wrapper files** in the repository root: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, and `gradle/wrapper/gradle-wrapper.properties`.

The current source handoff includes `gradle/wrapper/gradle-wrapper.properties` but **does not include** the wrapper launch scripts or `gradle-wrapper.jar`. Generate the authentic wrapper locally, using an installed Gradle 9.5.0 distribution or Android Studio's configured Gradle installation; do not create a placeholder JAR:

```bash
gradle wrapper --gradle-version 9.5.0 --distribution-type bin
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
5. Run the unit tests, inspect build output, install the APK, and perform the live hardware checklist before tagging/publishing `v1.0.0`.

## Static verification

From the project root, run the repository's verification scripts:

```bash
python scripts/verify_phase2.py
python scripts/verify_phase3.py
python scripts/verify_phase4.py
python scripts/verify_phase6.py
python scripts/verify_compile_fix.py
python scripts/verify_header_icon_fix.py
python scripts/verify_header_insets.py
python scripts/verify_system_bars.py
python scripts/verify_repo_hygiene.py
python scripts/verify_live_voltage_misfire_fix.py
python scripts/verify_unit_toggle.py
```

The current recorded suite totals **346 static checks across 11 scripts**. These scripts inspect source/resource invariants and regression conditions; they do not prove that the full Android dependency graph compiles, that Gradle/JUnit tasks pass, or that a given adapter/PCM supports a PID. See [`docs/LIVE_VOLTAGE_MISFIRE_GITHUB_READY_REPORT.md`](LIVE_VOLTAGE_MISFIRE_GITHUB_READY_REPORT.md) for the latest targeted verification notes, [`docs/HARDWARE_VALIDATION_v1.0.0.md`](HARDWARE_VALIDATION_v1.0.0.md) for the live test sheet, and [`docs/history/`](history/README.md) for development history.

## Safety and data interpretation

- Perform connection setup and diagnostic checks while parked, with the parking brake set. Do not operate the dashboard while driving.
- Use real adapter/PCM responses for live data. Simulator Mode is synthetic and should never be reported as a vehicle measurement.
- An enhanced GM Mode 22 DID may be unsupported by a particular PCM calibration. An explicit `No data` result is preferable to a guessed value; record the raw response and compare with a known-good scan tool.
- Read and preserve DTCs and relevant data before clearing codes. Only clear codes after intentionally confirming the action.
- For voltage validation, compare app results with the adapter's `ATRV` response and an independent meter/known-good scan tool; charging voltage varies with operating conditions.

## Repository hygiene and history

`.gitignore` excludes Android/Gradle outputs, IDE files, machine-specific SDK configuration, local exports, and signing secrets. The official Gradle wrapper files are intended to be committed so clean clones can use the same Gradle distribution. Previous phase and fix records are preserved under [`docs/history/`](history/README.md); older reports reflect the checks and limitations at the time they were written.
