# Vortex800 — Live Voltage and Total Misfires Fallback Fix

## Scope

Targeted live-telemetry repair for the 2000 Chevrolet Silverado 1500 5.3L V8 on SAE J1850 VPW. This change preserves repository, icon, header inset, `.gitignore`, README, `docs/history/` organization, and RPM title/readout offsets.

## Changes

### Control module voltage

- The repository continues to request standard Mode 01 PID `0142` first.
- When the PCM returns NO DATA, a negative `7F 01 12` response, malformed bytes, or an implausible voltage, the repository falls back to the ELM adapter supply-voltage query `AT RV` (`ATRV`).
- Both requests pass through the same `executeCommand()` serialized queue, so the existing minimum 50 ms cooldown applies to the fallback as well as all other commands.
- The voltage widget is rechecked before fallback TX. If the panel is no longer active, no fallback command is sent.
- `ElmAdapterVoltageDecoder` accepts typical replies such as `12.4V`, `12.4 V`, and responses containing the `ATRV` echo, rejects adapter errors/NO DATA and constrains output to a plausible 5–20 V range.
- If neither source returns a usable reading, the panel remains NO DATA; no voltage is fabricated.

The fallback is adapter supply voltage, which is useful as a voltage indicator but is not guaranteed to equal an internal PCM-reported module voltage. The original adapter reply is retained in `SensorReading.rawResponse` for diagnostics.

### GM Mode 22 total misfires

- The positive-response decoder continues to require the complete `62 + DID` marker when present, tolerating optional ECU headers and ISO-TP length bytes before the marker.
- It also accepts an exact one-byte (`00`) or two-byte (`0000`) payload when an upstream response processor has stripped the service/DID prefix. Arbitrary-length header text and negative `7F 22` responses remain rejected.
- The command handler retries parsing the original raw response if the normalized response did not retain the `62 + DID` prefix.
- Unsigned byte/word misfire counts are retained. Zero is explicitly a valid count: the repository publishes it through the `TOTAL_MISFIRES` StateFlow as `SensorStatus.VALID` instead of treating it as missing data.

## Files changed

Production Kotlin files:

- `app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt`
- `app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt`
- `app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt`

Tests and verification:

- Updated `app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt` with negative-response and ATRV parsing cases.
- Updated `app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt` with payload-only and zero-count cases.
- Updated `scripts/verify_phase4.py` so its existing Mode 22 check recognizes the new bounded payload-only support while still rejecting negative/malformed responses.
- Added `scripts/verify_live_voltage_misfire_fix.py` (29 targeted static checks).

No other project files were modified. In particular, `.gitignore`, root `README.md`, existing `docs/history/` files, launcher/vector resources, system-bar insets, gauge component/offsets, simulator, CSV logger, voice alerts, and Phase 2 handshake were preserved byte-for-byte.

## Verification boundary

- Existing baseline static suite: **224/224 passed**.
- New targeted voltage/misfire suite: **29/29 passed**.
- Combined static suite: **253/253 passed**.
- Standalone Kotlin smoke harness: **20/20 assertions passed** for voltage parsing/fallback command shape, negative Mode 01 response rejection, Mode 22 header/payload parsing, unsigned counts, and zero misfire values.
- File-hash comparison confirms the three production files and two unit-test files above, the Phase 4 verifier, the new targeted verifier, and this report are the only eight modified/added paths beyond the existing baseline (six modified, two added).
- A standalone Kotlin decoder harness is used where possible because this execution environment has no configured Android SDK or Gradle wrapper launcher. This does not replace the project's Gradle-driven JUnit run.
- No live Silverado/adapter connection was attached, so actual PCM Mode 22 DID availability and ATRV hardware response remain to be confirmed on the truck. Unsupported replies continue to produce NO DATA rather than invented data.
