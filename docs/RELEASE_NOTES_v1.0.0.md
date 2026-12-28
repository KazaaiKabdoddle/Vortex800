# Vortex800 v1.0.0 — Initial Release

Vortex800 is a customizable Android OBD-II dashboard focused on the GM J1850 VPW / Class 2 diagnostic environment found in the 2000 Chevrolet Silverado 1500 GMT800 5.3L V8 target configuration.

## Highlights

- **Custom dashboard:** drag-and-drop panel placement and resizing, analog dials, digital readouts, progress bars, and rolling sparklines.
- **Portrait and landscape layouts:** orientation-specific dashboard geometry and editing.
- **Themes and colors:** five theme choices plus an HSV/hex color editor, panel-specific warning thresholds, and alert highlighting.
- **Live OBD data:** standard Mode 01 PIDs and selected GM enhanced Mode 22 data identifiers when supported by the connected PCM calibration.
- **GM VPW diagnostic path:** explicit SAE J1850 VPW initialization, serialized requests, and a minimum 50 ms inter-command cooldown.
- **Voltage source fallback:** Mode 01 control-module voltage, GM ignition-1 voltage DID, and literal ELM `ATRV` response parsing when earlier sources are unavailable.
- **Enhanced-data fallbacks:** primary GM transmission-temperature, knock-retard, oil-pressure, and misfire queries with bounded alternate-DID/cylinder-counter paths.
- **DTC tools:** stored Mode 03 code reading and confirmed clearing.
- **Trip recording:** timestamped CSV logging with in-app save/export/share actions.
- **Threshold alerts:** Android TextToSpeech with tone fallback and mute control.
- **Simulator Mode:** explicitly synthetic values for desk/UI testing, separated from live PCM readings.
- **Unit controls:** MPH/km/h and °F/°C display preferences; raw/native sensor readings remain the basis for logging and thresholds.
- **Updated adaptive launcher icon and edge-to-edge system-bar handling.**

## Target hardware

- Android 8.0 / API 26 or newer.
- An adapter with actual SAE J1850 VPW / GM Class 2 support, connected by Classic Bluetooth SPP or Wi-Fi TCP as configured.
- Initial target vehicle: 2000 Chevrolet Silverado 1500 GMT800, 5.3L V8 (LM7), GM P01 PCM. The truck's transmission/RPO configuration and PCM calibration should be confirmed before enhanced PID expectations are applied.

## Important compatibility notes

- Generic Mode 01 availability and GM Mode 22 DID support vary by module and calibration. The application should display `No data` for an unsupported, missing, or invalid reply instead of inventing a measurement.
- For the target Silverado, validate the SAE J1850 VPW command order and 50 ms minimum spacing on the actual adapter.
- Verify voltage against the adapter's `ATRV` output and an independent reference. Charging-system voltage depends on operating conditions; use the accompanying hardware sign-off sheet to record conditions and measured results.
- Simulator Mode is synthetic and must not be represented as live vehicle data.
- Read and retain DTCs and test logs before intentionally clearing diagnostic codes.

## Maintainer release checklist

Before publishing this release, confirm the signed APK is attached and complete [`HARDWARE_VALIDATION_v1.0.0.md`](HARDWARE_VALIDATION_v1.0.0.md). Also verify that the official Gradle Wrapper files (`gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.jar`) are committed so a clean clone can build with the checked-in wrapper properties.

## Build

From the repository root, after the official Gradle Wrapper has been generated and committed:

```bash
./gradlew assembleDebug
./gradlew test
```

On Windows PowerShell, use:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
```
