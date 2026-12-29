# Supported Commands

Full list of supported commands.

## `AT` Commands (ELM327)
| Command | Name | Description |
| :- | :- | :-|
| `Z` | `RESET_ADAPTER` | Reset OBD Adapter |
| `WS` | `WARM_START` | OBD Warm Start |
| `SI` | `SLOW_INITIATION` | OBD Slow Initiation |
| `LP` | `LOW_POWER_MODE` | OBD Low Power Mode |
| `BD` | `BUFFER_DUMP` | OBD Buffer Dump |
| `BI` | `BYPASS_INITIALIZATION` | OBD Bypass Initialization Sequence |
| `PC` | `PROTOCOL_CLOSE` | OBD Protocol Close |
| `DP` | `DESCRIBE_PROTOCOL` | Describe Protocol |
| `DPN` | `DESCRIBE_PROTOCOL_NUMBER` | Describe Protocol Number |
| `IGN` | `IGNITION_MONITOR` | Ignition Monitor |
| `RN` | `ADAPTER_VOLTAGE` | OBD Adapter Voltage |
| `SP {X}` | `SELECT_PROTOCOL_{X}` | Select Protocol where `{X}` is an `ObdProtocols` constant |
| `AT {X}` | `SET_ADAPTIVE_TIMING_{X}` | Set Adaptive Timing Control where `{X}` is an `AdaptiveTimingMode` constant |
| `E{X}` | `SET_ECHO_{X}` | Set Echo where `{X}` is a `Switcher` constant |
| `H{X}` | `SET_HEADERS_{X}` | Set Headers where `{X}` is a `Switcher` constant |
| `L{X}` | `SET_LINE_FEED_{X}` | Set Line Feed where `{X}` is a `Switcher` constant |
| `S{X}` | `SET_SPACES_{X}` | Set Spaces where `{X}` is a `Switcher` constant |
| `ST {X}` | `SET_TIMEOUT` | Set Timeout where `{X}` is an `Int` value |

## Mode 01
| Command | Name | Description |
| -- | :- | :-|
| `00`, `20`, `40`, `60`, `80` | `AVAILABLE_COMMANDS_{RANGE}` | Available PIDs for each range, where `{RANGE}` is an `AvailablePIDsRanges` constant |
| `01` | `DTC_NUMBER` | Diagnostic Trouble Codes Number |
| `01` | `MIL_ON` | MIL ON/OFF |
| `01` | `MONITOR_STATUS_SINCE_CODES_CLEARED` | Monitor Status Since Codes Cleared |
| `04` | `ENGINE_LOAD` | Engine Load |
| `05` | `ENGINE_COOLANT_TEMPERATURE` | Engine Coolant Temperature |
| `06` | `SHORT_TERM_BANK_1` | Short Term Fuel Trim Bank 1 |
| `07` | `LONG_TERM_BANK_1` | Long Term Fuel Trim Bank 1 |
| `08` | `SHORT_TERM_BANK_2` | Short Term Fuel Trim Bank 2 |
| `09` | `LONG_TERM_BANK_2` | Long Term Fuel Trim Bank 2 |
| `0A` | `FUEL_PRESSURE` | Fuel Pressure |
| `0B` | `INTAKE_MANIFOLD_PRESSURE` | Intake Manifold Pressure |
| `0C` | `ENGINE_RPM` | Engine RPM |
| `0D` | `SPEED` | Vehicle Speed |
| `0E` | `TIMING_ADVANCE` | Timing Advance |
| `0F` | `AIR_INTAKE_TEMPERATURE` | Air Intake Temperature |
| `10` | `MAF` | Mass Air Flow |
| `11` | `THROTTLE_POSITION` | Throttle Position |
| `1F` | `ENGINE_RUNTIME` | Engine Runtime |
| `21` | `DISTANCE_TRAVELED_MIL_ON` | Distance traveled with MIL on |
| `22` | `FUEL_RAIL_PRESSURE` | Fuel Rail Pressure |
| `23` | `FUEL_RAIL_GAUGE_PRESSURE` | Fuel Rail Gauge Pressure |
| `2C` | `COMMANDED_EGR` | Commanded EGR |
| `2D` | `EGR_ERROR` | EGR Error |
| `2F` | `FUEL_LEVEL` | Fuel Level |
| `31` | `DISTANCE_TRAVELED_AFTER_CODES_CLEARED` | Distance traveled since codes cleared |
| `33` | `BAROMETRIC_PRESSURE` | Barometric Pressure |
| `34` | `OXYGEN_SENSOR_1` | Oxygen Sensor 1 |
| `35` | `OXYGEN_SENSOR_2` | Oxygen Sensor 2 |
| `36` | `OXYGEN_SENSOR_3` | Oxygen Sensor 3 |
| `37` | `OXYGEN_SENSOR_4` | Oxygen Sensor 4 |
| `38` | `OXYGEN_SENSOR_5` | Oxygen Sensor 5 |
| `39` | `OXYGEN_SENSOR_6` | Oxygen Sensor 6 |
| `3A` | `OXYGEN_SENSOR_7` | Oxygen Sensor 7 |
| `3B` | `OXYGEN_SENSOR_8` | Oxygen Sensor 8 |
| `41` | `MONITOR_STATUS_CURRENT_DRIVE_CYCLE` | Monitor Status Current Drive Cycle |
| `42` | `CONTROL_MODULE_VOLTAGE` | Control Module Power Supply |
| `43` | `ENGINE_ABSOLUTE_LOAD` | Engine Absolute Load |
| `44` | `COMMANDED_EQUIVALENCE_RATIO` | Fuel-Air Commanded Equivalence Ratio |
| `45` | `RELATIVE_THROTTLE_POSITION` | Relative Throttle Position |
| `46` | `AMBIENT_AIR_TEMPERATURE` | Ambient Air Temperature |
| `4D` | `TIME_TRAVELED_MIL_ON` | Time run with MIL on |
| `4E` | `TIME_SINCE_CODES_CLEARED` | Time since codes cleared |
| `51` | `FUEL_TYPE` | Fuel Type |
| `52` | `ETHANOL_LEVEL` | Ethanol Level |
| `5C` | `ENGINE_OIL_TEMPERATURE` | Engine Oil Temperature |
| `5E` | `FUEL_CONSUMPTION_RATE` | Fuel Consumption Rate |


## Mode 03

| Name | Description |
| :- | :- |
| `TROUBLE_CODES` | Trouble Codes |


## Mode 04

| Name | Description |
| :- | :- |
| `RESET_TROUBLE_CODES` | Reset Trouble Codes |


## Mode 07

| Name | Description |
| :- | :- |
| `PENDING_TROUBLE_CODES` | Pending Trouble Codes |


## Mode 09

| Command | Name | Description |
| :- | :- | :-|
| `02` | `VIN` | Vehicle Identification Number (VIN) |


## Mode 0A

| Name | Description |
| :- | :- |
| `PERMANENT_TROUBLE_CODES` | Permanent Trouble Codes |

## Vortex800-specific protocol rule

The supplied dashboard request targets a 2000 Chevrolet Silverado 1500 5.3L V8 using SAE J1850 VPW / GM Class 2. Phase 2 must issue these four commands sequentially and in exactly this order:

1. `ResetAdapterCommand()`
2. `SetEchoCommand(Switcher.OFF)`
3. `SetLineFeedCommand(Switcher.OFF)`
4. `SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)`

Do not substitute `AUTO`/CAN, and do not insert extra initialization commands before these four steps. Polling must be sequential on `Dispatchers.IO` with a minimum 50 ms delay between requests, and only active-screen PIDs should be requested.


## Diagnostic-accuracy notes (December 2026)

### Standard Mode 01 decoding

The standard fuel-trim mapping is:

| Request | Meaning | Conversion |
|---|---|---|
| `0106` | Short-term fuel trim, Bank 1 | `((A - 128) / 128) × 100%` |
| `0107` | Long-term fuel trim, Bank 1 | `((A - 128) / 128) × 100%` |
| `0108` | Short-term fuel trim, Bank 2 | `((A - 128) / 128) × 100%` |
| `0109` | Long-term fuel trim, Bank 2 | `((A - 128) / 128) × 100%` |

`0110` MAF is `(256 × A + B) / 100` g/s. `0111` absolute throttle position is `A × 100 / 255` percent. `010C` RPM is `(256 × A + B) / 4`. The parser now requires a matching positive service/PID, the expected byte count, one unambiguous frame, and no contradictory negative/NO DATA line. Extra/truncated/mismatched bytes are rejected instead of being partially decoded.

These PIDs being listed here does **not** establish that a specific PCM advertises them. Vortex800 currently validates individual replies; it does not yet run a dedicated `0100` / `0120` / `0140` capability-bitmap discovery scan. That scan is a reasonable future improvement, but has deliberately not been added to normal polling because it adds protocol traffic and requires verification on the target adapter/PCM.

### GM P01 Mode 22 (enhanced; not hardware-verified)

The request path uses the VPW physical request header `ATSH6C10F1`, then sends a two-byte DID plus the single-response selector `01` (for example, `22114101`), and restores the normal functional OBD header `ATSH686AF1` in a `finally` path. If header restoration fails, the connection is treated as unsafe and must be reinitialized. The tester/source address `F1` and the request/response shape are consistent with published GM J1850 VPW examples. See [ELM327/J1850 default-address reference](https://github.com/preet/libobdref/blob/master/definitions/obd2.xml) and [GM Mode 22 VPW example](https://gmtnation.com/forums/threads/class2-j1850-vpw-j2187-technical-question-look-for-a-tool.24746/).

| Feature | DID / request | Code interpretation | Evidence status |
|---|---|---|---|
| GM ignition voltage | `1141` (request `22 11 41 01`) | `A / 10` volts | Definition exists in the supplied GM data table; target-PCM response still unverified |
| Knock retard | `11A6` (request `22 11 A6 01`) | `A × 22.5 / 256` degrees | Definition and scale exist in supplied table; target-PCM response still unverified |
| Total/current-window misfire accumulator | `1200` (request `22 12 00 01`) | One-byte count; table says accumulator clears each 100 engine cycles | Definition exists in supplied table; target-PCM response still unverified |
| Current cylinder 1 counter | `1206` | One-byte count | Definition exists in supplied table; manual scan only; target-PCM response still unverified |
| Current cylinder 2 counter | `1205` | One-byte count | Definition exists in supplied table; manual scan only; target-PCM response still unverified |
| Current cylinder 3 counter | `1207` | One-byte count | Definition exists in supplied table; manual scan only; target-PCM response still unverified |
| Current cylinder 4 counter | `1208` | One-byte count | Definition exists in supplied table; manual scan only; target-PCM response still unverified |
| Current cylinder 5–8 counters | `11EA`–`11ED` | One-byte count, in cylinder order 5–8 | Definition exists in supplied table; manual scan only; target-PCM response still unverified |
| Transmission temperature | No request sent | No verified target-OSID DID/scale available in reviewed definitions | Unsupported / unverified; does not query `11BD` |
| Oil pressure | `115C` not queried | Available table describes sensor voltage, but target-OSID PSI scale is unknown | Unsupported scale; no PSI conversion is guessed |
| Knock fallback `125D` | No request sent | Could not verify matching definition in the reviewed files | Unverified; omitted |

All cylinder counters are read only when the user presses **Read GM Misfire Counters**. Normal dashboard polling does not continuously query eight cylinder DIDs or sum them into a fabricated total. The built-in Mode 06 UI explicitly refuses to decode unknown P01 monitor/test identifiers as misfire counts; a verified target-OSID test map is still required.

These definitions came from the project’s supplied GM data table; they are not physical captures from the user’s current PCM. A valid positive response is needed before the app can claim an individual DID is supported on that calibration.

### DTC requests and status

- Stored/confirmed DTCs are read with Mode `03` / positive service `43`.
- Pending DTCs are read with Mode `07` / positive service `47`.
- Permanent DTCs are read with Mode `0A` / positive service `4A`.
- A successful positive response with no codes is distinct from `NO DATA`, unsupported-service negative replies, timeouts, malformed payloads, and communication failure.
- Unknown DTCs retain their raw code and show `Description unavailable` rather than being suppressed.
- Mode `04` remains a separate action behind an explicit confirmation; it is never sent automatically.

### Design review: `tronikos/elm327_obdii`

The review adopted the project’s general ideas of structured PID metadata/decoding, explicit supported-PID discovery as a future capability, strict response association, and tests around adapter errors and malformed replies. Vortex800 retains its Android/Kotlin architecture and existing serialized J1850 VPW transport. CAN identifiers, ISO-TP framing, or Bluetooth-specific transport components from an unrelated implementation are not imported into this GM Class 2 request path. See [tronikos/elm327_obdii](https://github.com/tronikos/elm327_obdii).

## Verification boundary

Static checks and local parser fixtures do not establish vehicle support. The debug/release builds, supported-PID scan, Mode 03/07/0A results, Mode 22 DIDs, Mode 06, live RPM/TPS/fuel trim/MAF, and CSV behavior still need Android/adapter/physical Silverado validation. Do not use a single suspicious log value as proof a sensor or engine component is faulty.
