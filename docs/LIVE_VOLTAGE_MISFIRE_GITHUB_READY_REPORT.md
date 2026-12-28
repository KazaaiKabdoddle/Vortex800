# Vortex800 — Live Voltage & GM VPW Misfire Fix

## Scope

This change targets the live 2000 Chevrolet Silverado 5.3L / `GM_J1850_VPW` voltage and GM enhanced-PID read paths. It does not alter the vehicle profile, dashboard appearance, or unrelated transport/recording features.

## Fixes

### Adapter voltage (`PidType.VOLTAGE`)

- Retained Mode 01 PID `0142` as the first source.
- Added a per-connection-session unsupported cache for Mode 01 `0142`. `NO DATA` and negative reply `7F 01 12` cause later polling cycles to skip that request. The cache is cleared on connect, disconnect, simulator switch, and close/session reset.
- Added GM ignition-1 Mode 22 DID `221141`, decoded as `A / 10.0` volts.
- Added a literal raw-ASCII `ATRV\r` fallback on the existing active transport. The read path returns the ELM response text directly and does not route a decimal value or `V` suffix through hexadecimal response decoding. It uses the existing repository command mutex and 50 ms completion-to-next-command cooldown.
- `ElmAdapterVoltageDecoder` scans individual lines and accepts `14.5V`, `14.5 V`, and bare `14.5`; it ignores `ATRV`/`AT RV` echo, prompt, and error lines and accepts only finite values from 5.0 V through 20.0 V.
- Kept a library-compatible `ElmAdapterVoltageCommand` with `skipDigitCheck = true`. The live code uses the literal raw command because the inspected `kotlin-obd-api` 1.4.1 `ObdCommand.rawCommand` joins mode and PID with a space (`AT RV`).
- No fabricated voltage is used; the gauge remains `NO DATA` if all real sources fail.

### GM Mode 22 mappings

- Voltage: `221141`, `A / 10.0` V.
- Total misfires: query `221200` first and decode its unsigned A byte. On `NO DATA`, `7F 22 12`, or `7F 22 31`, cache the primary DID as unsupported for the session and query all eight cylinder-current DIDs in order: `221205`, `221206`, `221207`, `221208`, `2211EA`, `2211EB`, `2211EC`, `2211ED`. A total is published only when all eight actual counters are valid; partial sums are not presented as a total.
- Engine oil pressure: prioritize pre-2005 VPW DID `22115C` using `max((A * 0.65) - 17.5, 0)`, then retain `221470` as the alternate fallback.
- Transmission fluid temperature: prioritize VPW DID `221940` using `A - 40` °F, then retain the prior alternate DID fallback.
- Knock retard: prioritize VPW DID `2211A6` using `(22.5 * A) / 256`, then fall back to `22125D` using `A / 16`.
- Unsupported Mode 22 candidates are cached and skipped for the remainder of that connection session.

## Changed files

Production source:

- `app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt`
- `app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt`
- `app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt`

Tests and static verification:

- `app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt`
- `app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt`
- `scripts/verify_live_voltage_misfire_fix.py` (expanded targeted regression coverage)
- `scripts/verify_phase4.py` (updated two checks to validate the new DID-priority and formula implementation rather than the superseded logic)

No other production source/resource files were changed. `docs/history/` remains byte-for-byte unchanged; `.gitignore`, `README.md`, launcher icons, manifest/styles, `MainActivity.kt`, system-bar/header layout, gauge implementation/offsets, unit-toggle code, `TripCsvLogger.kt`, and `ThresholdAlertManager.kt` remain unchanged.

## Preserved invariants

- Four-step SAE J1850 VPW initialization remains in its original order: reset adapter, echo off, line feed off, select `SAE_J1850_VPW`.
- The shared 50 ms minimum inter-command cooldown remains in place. The raw `ATRV` request uses the same repository serialization mutex and cooldown.
- Dashboard unit toggles, portrait/landscape layout, RPM title/readout offsets, system-bar insets, adaptive launcher resources, CSV logging, and voice/threshold alerts were not modified.
- No simulator reading is used as a real voltage or misfire result.

## Verification

All repository static verification scripts pass: **346/346 checks** across 11 scripts. The previous 293-check baseline coverage remains passing; the targeted live-voltage/misfire verifier now adds 53 additional assertions over its prior 29-check version.

- Compile-fix: 12/12
- Header/icon: 27/27
- Header insets: 7/7
- Live voltage/GM misfire regression checks: 82/82
- Phase 2: 26/26
- Phase 3: 40/40
- Phase 4: 36/36
- Phase 6: 39/39
- Repository hygiene: 27/27
- System bars: 10/10
- Unit toggles: 40/40

Additional checks:

- Both updated decoder production files compiled with `kotlinc` against minimal API/model stubs, and the 14 corresponding Mode 01/Mode 22 test methods passed using a local JUnit assertion shim.
- `ObdRepository.kt` compiled with `kotlinc` against minimal Android/transport/library stubs and the bundled coroutines library. This checks Kotlin syntax and repository-level type flow against the stub contracts, not the Android Gradle dependency graph.
- Protected-file SHA-256 checks passed for `.gitignore`, `README.md`, launcher icon XML, adaptive icon XML, styles/manifest, `MainActivity.kt`, header/gauge UI, unit-toggle files, CSV logger, and threshold-alert manager.
- `docs/history/` compared equal to the base archive.
- ZIP archive integrity was checked after packaging.

## Validation limits

The project archive does not contain `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`, and no system Gradle executable is available in this environment. Therefore a full Android Gradle build, Android JUnit task, APK installation, and physical ELM327/PCM bench test were not performed. The live `ATRV` fix is based on the actual response format reported for the adapter and verified parser/transport source checks; its final 14.5 V reading must still be confirmed on the physical adapter.
