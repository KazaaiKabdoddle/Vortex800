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

For each query, save the request and the full raw reply, including negative responses (`7F 22 12`, `7F 22 31`) or `NO DATA`. Record which DID responded; enhanced PID support is calibration-dependent. Do not mark a DID as supported based only on a decoded value without a real reply.

| Item | Primary DID / request | Alternate / fallback | Raw response(s) | App value / unit | Result |
|---|---|---|---|---|---|
| Transmission fluid temperature | `22 19 40` | `22 11 BD` | __________________ | __________________ | ☐ Pass ☐ No data ☐ Fail |
| Knock retard | `22 11 A6` | `22 12 5D` | __________________ | __________________ | ☐ Pass ☐ No data ☐ Fail |
| Total misfires | `22 12 00` | Eight cylinder counters below | __________________ | __________________ | ☐ Pass ☐ No data ☐ Fail |
| Engine oil pressure | `22 11 5C` | `22 14 70` if configured | __________________ | __________________ | ☐ Pass ☐ No data ☐ Fail |
| Ignition-1 voltage (if used as fallback) | `22 11 41` | Adapter `ATRV` | __________________ | __________________ | ☐ Pass ☐ No data ☐ Fail |

### Total misfire fallback audit

The app should try `22 12 00` first. If the PCM reports unsupported / `NO DATA`, the fallback must request all eight current-cylinder counters and publish a total only when all eight readings are valid. `22 12 06` and `22 11 EA` are two of the cylinder-counter queries in this fallback, not proof by themselves that a complete total was obtained.

| Cylinder counter DID | Raw response | Decoded count / `No data` |
|---|---|---:|
| `22 12 05` | __________________________ | __________ |
| `22 12 06` | __________________________ | __________ |
| `22 12 07` | __________________________ | __________ |
| `22 12 08` | __________________________ | __________ |
| `22 11 EA` | __________________________ | __________ |
| `22 11 EB` | __________________________ | __________ |
| `22 11 EC` | __________________________ | __________ |
| `22 11 ED` | __________________________ | __________ |

All eight counters valid before publishing their sum: ☐ Pass ☐ Fail  &nbsp; Total shown / `No data`: __________________

For oil pressure, verify the app tries the pre-2005 VPW `22115C` path first. If that DID and the configured alternate both fail, the display must show `No data` rather than a guessed pressure: ☐ Pass ☐ Fail  &nbsp; Notes: _________________________________

## 4. Stored DTC read (Mode 03)

Read codes before clearing anything. Compare with a known-good scan tool if available. Record raw response, codes and status. Do not clear codes during this sign-off unless you have saved the original results and deliberately approved the clear.

| Check | Result / notes |
|---|---|
| Mode 03 request completed | ☐ Pass ☐ Fail |
| Raw response | ______________________________________________________________ |
| Stored DTCs / descriptions | ______________________________________________________________ |
| Reference scan tool comparison | ______________________________________________________________ |
| Codes saved before any clear | ☐ Yes ☐ No ☐ N/A |
| Clear operation intentionally tested after saving codes? | ☐ Yes ☐ No |

## 5. Trip CSV recording and export

1. Start a trip recording with Simulator Mode OFF.
2. Confirm recording indicator changes to active and samples arrive from the live connection.
3. Stop recording and use the in-app Save / Export / Share action.
4. Open the exported CSV and inspect header, timestamps, and multiple sample rows. Confirm numeric readings are raw/native-unit data rather than only the UI's converted display units.

| Check | Result / notes |
|---|---|
| Start / stop controls work | ☐ Pass ☐ Fail |
| Exported file name and location | ______________________________________________ |
| CSV opens successfully | ☐ Pass ☐ Fail |
| Headers, timestamps and multiple rows present | ☐ Pass ☐ Fail |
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
| Voltage and Mode 01 compared against reference | ☐ Pass ☐ Fail ☐ Not run |
| Mode 22 supported/unsupported results recorded honestly | ☐ Pass ☐ Fail ☐ Not run |
| DTC, CSV and alert checks completed | ☐ Pass ☐ Fail ☐ Not run |
| Outstanding issues documented | ☐ None ☐ See notes below |

Outstanding issues / follow-up: _____________________________________________________________

Tester signature: ____________________________________  Date: ______________________________

**Overall result:** ☐ PASS — ready for maintainer release review  ☐ FAIL — do not claim hardware validation complete
