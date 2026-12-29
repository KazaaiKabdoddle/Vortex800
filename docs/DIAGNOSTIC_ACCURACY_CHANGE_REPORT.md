# Vortex800 Diagnostic Accuracy Audit and Change Report

**Date:** December 27, 2026  
**Target:** 2000 Chevrolet Silverado 1500, 5.3L LM7, GM P01, SAE J1850 VPW  
**Status:** Source changes and targeted parser harness checks completed; Android build and all hardware verification remain outstanding.

## 1. Baseline and recovery

- Audited the provided `Vortex800-PHASE7-GITHUB-RELEASE-PREPARATION.zip` source snapshot.
- The snapshot did not contain a `.git` directory. An initial Git status, clean/dirty worktree determination, or commit could not be performed. A standalone original ZIP backup was preserved before changes: `Vortex800-PHASE7-GITHUB-RELEASE-PREPARATION-BACKUP.zip`.
- The snapshot includes `gradle/wrapper/gradle-wrapper.properties`, but not `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`. No installed Gradle distribution was available to run the Android build in this environment.
- Existing phase static-check scripts were run as the baseline of source invariants. These scripts are not a Gradle build and do not prove PCM behavior.
- No timestamped Silverado driving-trip CSV/raw adapter capture was present in the supplied project snapshot. The reported +52% trim and unusual driving MAF values therefore cannot be attributed conclusively to a sensor, engine condition, decoder, or response timing.

## 2. Findings and root causes

### Confirmed: standard fuel-trim bank/type mapping error

`PidType` mapped Mode 01 PID `07` as short-term Bank 2 and PID `08` as long-term Bank 1. The standard mapping is `06` STFT Bank 1, `07` LTFT Bank 1, `08` STFT Bank 2, and `09` LTFT Bank 2. The decoder formula was already correct: `((A - 128) / 128) × 100%`. The enum mapping was corrected so each PID now uses the right description and bank.

A raw byte of `0xC3` converts to `+52.34375%` under the standard formula. That makes such a value mathematically plausible but does not prove the raw byte was a fresh, correctly associated PCM response. No conclusion about the truck's fuel system is justified without that response and its request context.

### Confirmed: insufficient Mode 01 response association/shape checks

The previous Mode 01 parser accepted a matching service/PID marker without requiring an exact expected data length and unambiguous frame shape. A partial, extra-length, mismatched, negative, or mixed reply could be treated too permissively. Mode 01 parsing now validates the requested service/PID, required byte count, allowed frame offset, one unambiguous positive frame, and contradictory error/negative-response conditions before decoding RPM, TPS, trims, MAF, and other supported PIDs. The standard formulas for RPM, TPS and MAF were not changed; validation around them was tightened.

### Confirmed: GM Mode 22 commands needed explicit VPW framing

The earlier implementation sent enhanced DIDs through a generic command object and did not explicitly apply the physical VPW request header used by the inspected GM Mode 22 implementation references. The enhanced transaction now uses the serialized raw adapter path: `ATSH6C10F1`, `22<DID>01`, validate the `6CF110` response header and matching `62<DID>` data, then restore `ATSH686AF1`. Header restoration is attempted even if the first header acknowledgement is malformed or rejected. A restoration failure raises a transport error so subsequent polling must not silently continue under an unknown header.

This is a narrowly scoped Mode 22 transport change. The existing four-step adapter initialization remains unchanged and still selects SAE J1850 VPW explicitly; no CAN/autodetect fallback was introduced. The usual serialization and minimum 50 ms completion-to-next-command cooldown remain required. Physical adapter/PCM acceptance is not yet verified.

### Confirmed: unverified Mode 22 DIDs/scales had been exposed as gauges

The supplied P01 definition table identified `0x11BD` as an EGR trip-sample count, not transmission temperature. It identified `0x115C` as an engine-oil-pressure sensor voltage but did not provide a trustworthy PSI scale for the target OSID. No sufficiently trustworthy matching target definition was found for `0x1940` transmission temperature or `0x125D` knock retard. Those unsupported guesses/fallbacks are no longer sent or converted into live gauges.

Definition candidates with traceable interpretation are retained but are not claimed verified on the truck:

- `0x1141`: ignition voltage, `A / 10` V.
- `0x11A6`: knock retard, `A × 22.5 / 256` degrees.
- `0x1200`: one-byte current-window total misfire accumulator, described by the source data as cleared approximately every 100 engine cycles.
- Current counters: cylinder 1 `0x1206`, cylinder 2 `0x1205`, cylinder 3 `0x1207`, cylinder 4 `0x1208`, cylinders 5–8 `0x11EA`–`0x11ED`.

These mappings are documented definition evidence, not proof that the target OS/calibration responds to them. Normal polling requests only the total counter where enabled. Cylinder-specific counters are queried only through an explicit manual scan; missing or unsupported replies are not summed or displayed as zero. Mode $06 remains unparsed because there is no verified P01 test-ID/component mapping in the inspected reference set.

### Confirmed: DTC retrieval previously covered only stored Mode 03

A dedicated response parser and query model now keep stored/confirmed Mode `03`, pending Mode `07`, and permanent Mode `0A` in separate queries and result categories. Successful positive empty responses are distinct from adapter `NO DATA`, an unsupported negative response, malformed/truncated payloads, and communication errors. Duplicate DTCs are deduplicated, multiple codes are decoded, P0300–P0308 descriptions are included, and unknown raw codes remain visible with `Description unavailable`. Clearing remains a separate explicit confirmation action; no automatic clear was added.

### Confirmed: telemetry logging lacked enough data-quality context

The trip CSV now requests essential diagnostic telemetry during an active recording regardless of visible dashboard widgets: RPM, speed, coolant, TPS, Bank 1 and Bank 2 fuel trims, MAF, voltage, and the configured total-misfire value. Existing leading `ISO_Timestamp`, `Elapsed_Sec`, and PID columns are preserved; appended diagnostics include each PID's status, source, last-success time, raw response, and error reason, along with DTC/misfire scan fields when queried. Wall-clock ISO instants and monotonic elapsed time are separated. A numeric value is exported only if the associated reading is `VALID`, its source is present, and its number is finite; otherwise the CSV exports `No data`. Misfire scan counts have the same status guard.

The dashboard also withholds an old numeric value after a PID is reactivated until a new reading is received, and the gauge shows No data / Unsupported / Error status with the diagnostic reason where available.

### Symptom analysis: TPS, RPM recovery, fuel trim, and MAF

The standard TPS (`0111`) formula `A × 100 / 255`, MAF (`0110`) formula `(256 × A + B) / 100 g/s`, and RPM (`010C`) formula `(256 × A + B) / 4 rpm` were already correct. The verified change was request/response validation and freshness handling, not a claim that a TPS fault or MAF fault was diagnosed. RPM dipping after throttle release may reflect normal idle control/transient behavior, an engine issue, or invalid/stale telemetry; there is no raw trip capture here to separate those possibilities. No vehicle parts should be replaced based on the present application readings alone.

## 3. Files changed

### Application source

- `app/src/main/java/com/vortex800/dash/logging/TripCsvLogger.kt` — essential telemetry capture, monotonic elapsed time, quality/source/freshness/raw/error fields, DTC and optional misfire scan CSV fields; suppress invalid numbers.
- `app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt` — correct Mode 01 fuel-trim PID mapping and enhanced identifier declarations.
- `app/src/main/java/com/vortex800/dash/model/SensorReading.kt` — explicit quality/status/source/freshness/raw/error metadata.
- `app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt` — strict response association and frame/length validation.
- `app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt` — narrowly defined GM P01 DIDs, accurate scale definitions, rejection of unverified DIDs and malformed replies.
- `app/src/main/java/com/vortex800/dash/obd/DtcResponseParser.kt` — new separate Mode 03/07/0A query/result parser and safe DTC fallback descriptions.
- `app/src/main/java/com/vortex800/dash/obd/GmMisfireDiagnostics.kt` — new explicit manual misfire report model, per-cylinder DID definitions, status-aware display/CSV.
- `app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt` — preserved handshake/cooldown, physically framed GM VPW Mode 22 requests and safe header restore, DTC categories, explicit unsupported/error states, manual misfire scan, freshness/error publication.
- `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt` — display No data, Unsupported, Error and available diagnostic context.
- `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt` — DTC categories, manual GM misfire scan and recording-required PID collection; no automatic clear or continuous cylinder polling.

### Regression tests

- `app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt`
- `app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt`
- `app/src/test/java/com/vortex800/dash/obd/DtcResponseParserTest.kt`
- `app/src/test/java/com/vortex800/dash/logging/TripCsvFormatterTest.kt`

Tests cover fuel-trim bank/type formula, RPM/MAF/TPS formulas, invalid/truncated/mismatched frames, the known Mode 22 scales and cylinder map, withheld unverified DIDs, DTC multiple/empty/negative/malformed/unknown cases, and CSV validity/raw/error fields. A specific regression test verifies a non-VALID misfire result cannot export an apparent numeric count.

### Static verifiers and documentation

- `scripts/verify_live_voltage_misfire_fix.py`
- `scripts/verify_phase2.py`
- `scripts/verify_phase3.py`
- `scripts/verify_phase4.py`
- `scripts/verify_unit_toggle.py`
- `README.md`
- `docs/SUPPORTED_COMMANDS.md`
- `docs/HARDWARE_VALIDATION_v1.0.0.md`
- `docs/RELEASE_NOTES_v1.0.0.md`

The old phase-history documents were retained as historical snapshots; their older DID assumptions are superseded by this report and updated hardware checklist.

## 4. `tronikos/elm327_obdii` design comparison

The inspected project README describes several useful design concepts: structured decoding metadata, standard and vehicle-specific PID definitions, PID query-plan listing, voltage-gated polling, adapter probing/recovery, and direct adapter smoke/debug tooling ([project README](https://github.com/tronikos/elm327_obdii)). Vortex800 adopts the portions that fit its current architecture: more explicit sensor status/source/raw metadata, strict decoder checks, controlled PID requirements during logging, separation of optional GM enhanced scans from ordinary polling, and additional automated parser checks.

The repository's advertised BLE-oriented discovery/configuration flow and CAN `ATSH`/`ATCRA` context are not copied as-is. This project currently targets Android Bluetooth SPP/Wi-Fi TCP and GM SAE J1850 VPW. The physical header change is only for the enhanced VPW request transaction. A dedicated standard Mode 01 supported-PID bitmap discovery scan (`0100`, `0120`, `0140` etc.) remains a documented future improvement, not something silently added to the active poll loop. Any future discovery feature should be opt-in/controlled, test the bitmap bit ordering and response validation, and be measured against the actual adapter/PCM.

The framing change is consistent with documented GM VPW examples using `ATSH 6C 10 F1`, suffix `01`, and a reply header of `6C F1 10`, but those public examples are from other GM vehicles and do not prove that this Silverado's OSID supports any of the configured DIDs ([GM VPW Mode 22 examples and addressing discussion](https://gmtnation.com/forums/threads/class2-j1850-vpw-j2187-technical-question-look-for-a-tool.24746/)).

## 5. Test results

### Local parser test harness

**26 passed, 0 failed.** Tests were compiled/executed using the Kotlin compiler with local stubs for external OBD and JUnit APIs. This is a targeted source/parser harness; it is **not** the project's Gradle/JUnit task and does not compile the complete Android application.

### Static source checks

**311/311 checks passed across 11 `scripts/verify_*.py` scripts** after the changes. These checks assert source structure and regression invariants; they do not prove runtime behavior or hardware support.

### Not tested

- Gradle dependency sync, full Android/Kotlin build, lint, and Gradle/JUnit test task.
- Debug APK build or release APK build/signing.
- Android installation and UI interaction.
- Physical adapter communication, raw header acknowledgements, timeout/recovery behavior, or real J1850 VPW command timing.
- Bench PCM response testing.
- Actual Silverado live readings, stored/pending/permanent codes, startup misfire event, cylinder counters, and comparison against a trusted scan tool.
- Driving CSV data review; no applicable log was available in this supplied project snapshot.

## 6. GM misfire support matrix

| Feature | Request path | Evidence/decoder | Verified on target P01? |
|---|---|---|---|
| Stored/confirmed DTCs | Mode `03` | Standard positive response `43`; parser handles multiple/empty/error states | No — source/test only |
| Pending DTCs | Mode `07` | Standard positive response `47`; separate status/category | No — source/test only |
| Permanent DTCs | Mode `0A` | Standard positive response `4A`; separate status/category | No — source/test only |
| P0300–P0308 decoding | Two-byte encoded DTC payloads from the above categories | Unit-test fixtures plus lookup; unknown codes retained raw with unavailable-description text | No — parser tests only |
| Mode `$06` | Not configured | No P01 test-ID/component definitions verified; remains undecoded/unverified | No |
| Total/current-window misfire count | GM Mode `22`, DID `0x1200`, suffix `01` | One-byte count definition; strict header/DID/data validation | No — DID support unverified |
| Cylinder 1 current counter | GM Mode `22`, DID `0x1206`, suffix `01` | One-byte definition mapping | No — DID support unverified |
| Cylinder 2 current counter | GM Mode `22`, DID `0x1205`, suffix `01` | One-byte definition mapping | No — DID support unverified |
| Cylinder 3 current counter | GM Mode `22`, DID `0x1207`, suffix `01` | One-byte definition mapping | No — DID support unverified |
| Cylinder 4 current counter | GM Mode `22`, DID `0x1208`, suffix `01` | One-byte definition mapping | No — DID support unverified |
| Cylinder 5–8 current counters | GM Mode `22`, DIDs `0x11EA`–`0x11ED`, suffix `01` | One-byte definition mapping | No — DID support unverified |

The manual scan status is not equivalent to an automatic claim that the engine misfired. A stored or pending P030x is evidence from the PCM; a clean list does not disprove a transient startup event. Counter availability/window semantics must be confirmed with real replies and the matching PCM calibration.

## 7. Outstanding work / data needed

1. Generate authentic Gradle wrapper files using a trusted Gradle distribution, then run dependency sync, `test`, lint if configured, and `assembleDebug`.
2. On the actual truck, collect raw request/reply logs for Mode 01 `010C`, `0111`, `0106`–`0109`, and `0110` with timestamps and statuses. Compare against a known-good scan tool if possible.
3. Capture DTC results separately for `03`, `07`, and `0A` without clearing codes; retain raw replies and adapter error messages.
4. Manually run the GM misfire scan while parked, preserving the actual P01 OS/calibration identifiers, DID requests, headers, positive/negative responses and update times. Check that counts are consistent with another scan tool before relying on them.
5. Verify `ATSH6C10F1`/`ATSH686AF1`, actual adapter replies, and recovery after a rejected/malformed header acknowledgement on the target adapter. If the adapter does not support this framing, do not interpret the request write as PCM support.
6. Obtain and inspect the actual driving CSV/raw diagnostic log to investigate the reported MAF jumps and approximately +52% trim.
7. Keep Mode 06, transmission temperature, and oil pressure unverified until trustworthy P01 OSID-specific identifiers, response structures, and formulas are documented and tested.

## 8. Release safety

- The original ZIP backup was preserved separately; the new output is a separate archive.
- A Git checkpoint/commit was not possible because the supplied source snapshot did not contain `.git` metadata. Import the updated source into the existing local Git repository only after reviewing its diff and branch state.
- No keystore, signing password, `keystore.properties`, or new signing configuration was added.
- No existing release APK was replaced; no release/debug APK was generated by this workflow.
- Adapter, bench PCM, and actual Silverado verification remain **Not tested**. Do not announce this build as hardware-verified or production-ready on the basis of static checks alone.

## 9. Follow-up compile fix — explicit return in raw adapter command

A subsequent Android Studio build reported `NO_RETURN_IN_FUNCTION_WITH_BLOCK_BODY` at `ObdRepository.kt:668`. The function `executeRawAdapterCommandLocked(command: String): String` used a `try` expression as the final statement of a block-bodied function. Kotlin block-bodied functions require an explicit `return` here. Updated the function to `return try { ... } finally { ... }`.

This is a narrowly scoped compile fix. The response value, blank-response guard, serialized command mutex, adapter write/read path, and `lastCommandCompletedAtMs` update in `finally` remain unchanged. Added `scripts/verify_raw_adapter_return_fix.py` to guard the explicit return and those key invariants.

This change has not been validated by a full Android Gradle build in this environment; the project archive does not include `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`.
