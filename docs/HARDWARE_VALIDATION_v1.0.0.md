# Vortex800 v1.0.0 — Hardware Bench / Truck Sign-Off

**Purpose:** Record real-device validation on the target truck. Complete this sheet with Simulator Mode **OFF** for every live test. A missing/unsupported response must remain `No data`; do not substitute simulated values.

## Test identification

| Field | Record |
|---|---|
| Test date / time | ______________________________________________ |
| Tester | ______________________________________________ |
| Vehicle | 2000 Chevrolet Silverado 1500 GMT800 |
| Engine / transmission | 5.3L V8 LM7 / 4L60E (verify truck configuration) |
| VIN (last 8 only) | ______________________________________________ |
| PCM OS / calibration, if known | ______________________________________________ |
| Android device / OS | ______________________________________________ |
| Vortex800 build / Git commit | ______________________________________________ |
| Adapter model / firmware | ______________________________________________ |
| Connection | ☐ Bluetooth SPP  ☐ Wi-Fi TCP  ☐ Other: __________________ |
| Independent meter / reference scanner | ______________________________________________ |
| Battery voltage before test | __________ V |

**Safety:** Vehicle stationary, parking brake set, transmission in Park, test area ventilated, and cables secured: ☐ Confirmed. Never perform this checklist while driving. Save codes/logs before any intentional DTC clear.

## 1. Connection and SAE J1850 VPW handshake

Select the live adapter/PCM connection. Confirm Simulator Mode is OFF and the app identifies the active protocol as SAE J1850 VPW / GM Class 2. The required command semantics/order are adapter reset, echo off, line feed off, explicit VPW selection (`ATZ` → `ATE0` → `ATL0` → `ATSP2`).

| Order | Command | Expected response/behavior | Raw response / observed result | Completion-to-next-command spacing ≥ 50 ms? |
|---:|---|---|---|---|
| 1 | `ATZ` | Adapter reset/banner; command completes | ______________________________ | ☐ Pass ☐ Fail |
| 2 | `ATE0` | Echo disabled / accepted | ______________________________ | ☐ Pass ☐ Fail |
| 3 | `ATL0` | Linefeeds disabled / accepted | ______________________________ | ☐ Pass ☐ Fail |
| 4 | `ATSP2` | SAE J1850 VPW selected / accepted | ______________________________ | ☐ Pass ☐ Fail |

Handshake order correct: ☐ Pass ☐ Fail  &nbsp; Adapter remains connected: ☐ Pass ☐ Fail  &nbsp; Simulator OFF: ☐ Pass ☐ Fail

Notes / command log location: ______________________________________________________________

## 2. Live voltage and Mode 01

With the engine running and charging system stabilized, record the app reading and an independent reference. The target check range requested for this sign-off is **13.8–14.4 V while charging**. Temperature, load, battery state, and regulator behavior can affect actual readings; investigate discrepancies rather than assuming they are a display bug.

| Measurement | Raw / app value | Independent reference | Pass / Fail / N/A |
|---|---:|---:|---|
| Battery posts, engine running | ______ V | ______ V | ☐ Pass ☐ Fail |
| Adapter `ATRV` (literal command) | ______ V | ______ V | ☐ Pass ☐ Fail |
| Mode 01 control-module voltage `0142` | ______ V / `No data` | ______ | ☐ Pass ☐ Fail |
| GM ignition-1 voltage DID `221141` if needed | ______ V / `No data` | ______ | ☐ Pass ☐ Fail |
| Charging range at test conditions | ☐ 13.8–14.4 V ☐ Outside range | Notes: __________________ | ☐ Pass ☐ Investigate |

Check standard Mode 01 PIDs using the real PCM response. Record any `No data` and compare with a known-good scan source; not all generic PIDs are supported by every module.

| Mode 01 PID | Expected signal | App value / unit | Raw response or note | Result |
|---|---|---|---|---|
| `010C` | Engine RPM | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `010D` | Vehicle speed (test only while safely stationary/appropriate) | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `0105` | Coolant temperature | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `010F` | Intake air temperature | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `010B` | Intake manifold pressure | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `0111` | Throttle position | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `0106` / `0107` | Short-term fuel trim, banks 1 / 2 | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `0108` / `0109` | Long-term fuel trim, banks 1 / 2 | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |
| `0110` | MAF (if supported) | __________________ | __________________ | ☐ Pass ☐ Fail ☐ N/A |

## 3. GM Mode 22 — P01 / VPW enhanced data

Mode 22 requests use the target VPW physical-request framing. The app temporarily selects request header `6C 10 F1`, sends `22 DID 01`, validates the matching response header `6C F1 10`, and restores the normal functional header `68 6A F1`. This is a source-level implementation requirement, not proof of support on the actual PCM. Save the exact transmitted command and full adapter reply for every test.

| Item | DID / interpretation | Source confidence before vehicle test | Raw response / app result | Result |
|---|---|---|---|---|
| GM ignition voltage | `0x1141`, one-byte `A / 10` volts | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Knock retard | `0x11A6`, one-byte `A × 22.5 / 256` degrees | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Total current-window misfire accumulator | `0x1200`, one-byte count; source says it resets about every 100 engine cycles | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Cylinder 1 current counter | `0x1206` | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Cylinder 2 current counter | `0x1205` | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Cylinder 3 current counter | `0x1207` | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Cylinder 4 current counter | `0x1208` | Definition found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Cylinders 5–8 current counters | `0x11EA`, `0x11EB`, `0x11EC`, `0x11ED` | Definitions found; target PCM unverified | ______________________________ | ☐ Pass ☐ No data ☐ Fail |
| Transmission fluid temperature | No request configured | Unsupported/unverified; do not infer `0x1940` | Not queried | ☐ Correctly withheld |
| Engine oil pressure | No pressure conversion configured for `0x115C` | Sensor-voltage definition only; PSI scale unverified | Not queried | ☐ Correctly withheld |
| Mode $06 misfire result | No P01 test-ID/component mapping configured | Undecoded/unverified | Not decoded | ☐ Correctly withheld |

**Important DID safeguards:** `0x11BD` was identified in the supplied data table as an EGR trip-sample count, not transmission temperature. `0x125D` has no verified knock-retard definition in the inspected source set and is not queried. `0x115C` is described as an engine-oil-pressure sensor voltage, but no trustworthy target-OSID pressure conversion was established, so the app must not present it as PSI. The `0x1200` total is a current-window accumulator, not a lifetime/historical total. Never sum partial cylinder responses or interpret missing counters as zero.

### Manual cylinder-counter scan

The per-cylinder request set is issued only from the explicit **Read GM Misfire Counters** action; it is not added to the regular live polling loop. Record status as well as raw response for each result.

| Cylinder | DID | Raw response | Status / count |
|---|---|---|---|
| 1 | `0x1206` | __________________________ | __________________ |
| 2 | `0x1205` | __________________________ | __________________ |
| 3 | `0x1207` | __________________________ | __________________ |
| 4 | `0x1208` | __________________________ | __________________ |
| 5 | `0x11EA` | __________________________ | __________________ |
| 6 | `0x11EB` | __________________________ | __________________ |
| 7 | `0x11EC` | __________________________ | __________________ |
| 8 | `0x11ED` | __________________________ | __________________ |

These counters, if answered, are a snapshot of the GM-defined current counters, not a retroactive proof of the reported startup event. A clean or unsupported result does not prove no misfire occurred.

## 4. Stored, pending, and permanent DTC reading

Read and save codes before clearing anything. Run the three categories separately: Mode `03` stored/confirmed, Mode `07` pending, and Mode `0A` permanent (where the module supports it). Compare results with a known-good scan tool if available. Never clear existing codes as part of this validation.

| Check | Mode 03 | Mode 07 | Mode 0A |
|---|---|---|---|
| Request attempted and timestamp recorded | __________ | __________ | __________ |
| Raw response saved | __________ | __________ | __________ |
| App distinguishes positive empty, no data, unsupported, and malformed/error | __________ | __________ | __________ |
| Codes and descriptions displayed separately | __________ | __________ | __________ |
| `P0300`–`P0308` raw-code/description handling checked | __________ | __________ | __________ |
| Reference scan-tool comparison | __________ | __________ | __________ |

The parser should preserve unknown raw codes with “Description unavailable.” Negative responses and timeouts must not become a successful empty DTC list. Verify that clearing is never automatic and only follows the explicit confirmation prompt; for this checklist, leave existing codes intact.

## 5. Trip CSV recording and export

1. Start a trip recording with Simulator Mode OFF.
2. Confirm recording indicator changes to active and samples arrive from the live connection.
3. Stop recording and use the in-app Save / Export / Share action.
4. Open the exported CSV and inspect the original leading timestamp / elapsed / PID columns plus appended status, source, last-success time, raw-response, and error fields. Confirm invalid/missing values say `No data`; no placeholder number or stale value is exported as a fresh valid reading. Check the recorded essentials include RPM, TPS, both banks’ STFT/LTFT, MAF, voltage, and the currently configured total misfire value. DTC details and cylinder-counter details are only meaningful if a real DTC/misfire scan was performed. Numeric readings must be native-unit data, not only UI-converted values.

| Check | Result / notes |
|---|---|
| Start / stop controls work | ☐ Pass ☐ Fail |
| Exported file name and location | ______________________________________________ |
| CSV opens successfully | ☐ Pass ☐ Fail |
| Headers, ISO timestamps, monotonic elapsed time and multiple rows present | ☐ Pass ☐ Fail |
| Status/source/freshness/raw/error fields match the live readings | ☐ Pass ☐ Fail |
| Missing/unsupported/malformed readings export `No data`, not zero | ☐ Pass ☐ Fail |
| Essential telemetry includes TPS, both trim banks, MAF and misfire status | ☐ Pass ☐ Fail |
| Live readings only (no simulator values) | ☐ Pass ☐ Fail |
| CSV reviewed / attached to test notes | ☐ Yes ☐ No |

## 6. Threshold / voice alerts

Test while parked. Pick a supported PID and a safe threshold. Verify the configured threshold produces the expected alert and that mute/unmute and alert cooldown behave correctly. A controlled Simulator Mode test may be used to verify TTS plumbing, but must be marked as simulated and does not count as live PCM verification.

| Check | Method (live / simulator) | Result / notes |
|---|---|---|
| Threshold entered and saved | __________________ | ☐ Pass ☐ Fail |
| Voice/TTS or fallback tone triggered | __________________ | ☐ Pass ☐ Fail |
| Mute/unmute works | __________________ | ☐ Pass ☐ Fail |
| Cooldown avoids repeated alert spam | __________________ | ☐ Pass ☐ Fail |
| Live alert confirmed separately from simulator | __________________ | ☐ Pass ☐ Fail ☐ N/A |

## 7. Final sign-off

| Release gate | Result |
|---|---|
| Gradle `assembleDebug` successful from a clean/synced project | ☐ Pass ☐ Fail ☐ Not run |
| Gradle unit tests completed | ☐ Pass ☐ Fail ☐ Not run |
| APK installed and opened on target Android device | ☐ Pass ☐ Fail ☐ Not run |
| VPW handshake and 50 ms spacing verified | ☐ Pass ☐ Fail ☐ Not run |
| Voltage, RPM, TPS, fuel trims and MAF compared against raw replies/reference | ☐ Pass ☐ Fail ☐ Not run |
| Mode 22 supported/unsupported results recorded honestly with raw replies | ☐ Pass ☐ Fail ☐ Not run |
| Modes 03, 07 and 0A error/empty distinctions checked | ☐ Pass ☐ Fail ☐ Not run |
| Mode 06 remains explicitly unverified unless P01 test IDs are documented | ☐ Pass ☐ Fail ☐ Not run |
| DTC, CSV and alert checks completed | ☐ Pass ☐ Fail ☐ Not run |
| Outstanding issues documented | ☐ None ☐ See notes below |

Outstanding issues / follow-up: _____________________________________________________________

Tester signature: ____________________________________  Date: ______________________________

**Overall result:** ☐ PASS — ready for maintainer release review  ☐ FAIL — do not claim hardware validation complete
