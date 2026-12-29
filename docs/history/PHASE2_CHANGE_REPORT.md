# Vortex800 — Phase 2 Change Report

## Summary

Renamed the Phase 1 project to **Vortex800** and implemented the transport, protocol repository, simulator, per-PID StateFlows, active-widget polling, basic connection testing UI, and DTC command methods. Scope intentionally stops before Phase 3 gauge editor/drag-and-drop work.

## Project rename

- Gradle project: `Vortex800`.
- Android `namespace`: `com.vortex800.dash`.
- Android `applicationId`: `com.vortex800.dash`.
- Launcher display name: `Vortex800`.
- Theme resource: `Vortex800Theme`.
- All Kotlin source and test package declarations and directory paths use `com.vortex800.dash` and its subpackages.
- App version incremented to `0.2.0-phase2` / version code `2`.

## Phase 2 implementation

### Transport manager

`ObdConnectionManager.kt` provides:

- Classic Bluetooth SPP connections using UUID `00001101-0000-1000-8000-00805F9B34FB`.
- Paired device enumeration and Android 12+ checks for `BLUETOOTH_CONNECT` and `BLUETOOTH_SCAN`; the UI uses the Android runtime permission launcher.
- Wi-Fi TCP transport with configurable host/port and defaults `192.168.0.10:35000`.
- Explicit simulator lifecycle; synthetic readings are emitted with `ReadingSource.SIMULATOR` and never represented as real PCM data.

### Repository and protocol

`ObdRepository.kt`:

- Exposes `StateFlow<ConnectionState>` with Disconnected, Connecting, InitializingVPW, Connected, and Error states.
- Exposes a stable `Map<PidType, StateFlow<SensorReading>>` so each panel can subscribe to its own PID.
- Executes the four mandatory initialization commands in the exact specified order and does not select CAN or protocol autodetection:
  1. `ResetAdapterCommand()`
  2. `SetEchoCommand(Switcher.OFF)`
  3. `SetLineFeedCommand(Switcher.OFF)`
  4. `SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)`
- Serializes all transport commands and guarantees at least 50 ms from command completion to the next command start, including polling and DTC commands.
- Polls distinct PIDs present in the current `DashboardWidget` list and rechecks the active list before each request.
- Converts missing/malformed/unsupported PID responses to `SensorStatus.NO_DATA` rather than fabricated values.
- Provides explicit read and clear methods using `TroubleCodesCommand` and `ResetTroubleCodesCommand`; DTC actions reject simulator mode.
- Provides optional bounded reconnect attempts after detected transport failures and resets readings when a connection mode is changed.

### PID decoder and simulator

- `Mode01PidCommand.kt` sends standard Mode 01 requests for every `PidType` from the Phase 1 enum and uses the standard PID formulas to decode actual reply bytes.
- `SimulatorEngine` generates fluctuation for every enum PID at 10 updates per second. The main screen labels synthetic values.
- Added `Mode01PidDecoderTest.kt` for RPM/header parsing, coolant temperature, fuel trim, throttle, MAF, voltage, and No-data rejection.

### Phase 2 verification UI

The starter Compose screen now includes paired Bluetooth adapter selection, Wi-Fi IP/port fields, simulator start/stop, connection status, auto-reconnect toggle, per-PID readouts, stored DTC reading, and a confirmation dialog before sending Mode 04.

## Checks performed in this environment

- Static scan confirms no legacy `com.trailcore.*` package remains in active Kotlin source/test paths.
- Static verifier result: **26/26 checks passed**, including application ID, namespace, root project name, display name, theme, protocol command order, required delay, active PID filtering, StateFlow map, simulator coverage, DTC methods, XML parsing, and version-catalog TOML parsing.
- Compiled the transport/repository/decoder Kotlin sources using local minimal Android and OBD-library API stubs to catch Kotlin syntax/type-flow issues; this is not an Android or actual-library build.
- Ran 9 decoder smoke assertions plus decoder-path checks for all **20 Phase 1 PIDs** against the compiled pure decoder; all passed. JUnit tests are included in the project but **were not executed via Gradle** because Gradle dependencies and Android tooling are not available here.
- ZIP archive integrity passed after packaging.

## Not verified

- Gradle sync, Kotlin/Compose compilation, JUnit execution, APK generation, Android runtime permission prompt/device behavior, Bluetooth SPP connection, Wi-Fi TCP adapter connection, real ELM327 response parsing, J1850 VPW bus initialization, automatic reconnection on actual hardware, and real bench-PCM DTC behavior.
- The current environment has Java 21 but no Gradle executable or configured Android SDK. The stub compilation does not validate actual binary compatibility with `kotlin-obd-api`/Android APIs. Do not treat source-level checks as proof of a successful Android build or real-adapter operation.

## Main files added or changed

- `app/src/main/java/com/vortex800/dash/MainActivity.kt`
- `app/src/main/java/com/vortex800/dash/model/SensorReading.kt`
- `app/src/main/java/com/vortex800/dash/transport/ConnectionState.kt`
- `app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt`
- `app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt`
- `app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt`
- `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`
- `app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt`
- `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/styles.xml`, and `app/src/main/res/values/strings.xml`.
