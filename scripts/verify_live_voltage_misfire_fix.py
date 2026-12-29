#!/usr/bin/env python3
"""Static regression checks for verified OBD decoding, GM VPW requests, and diagnostic accuracy.

These checks inspect source structure only. They do not replace JUnit/Gradle builds or hardware tests.
Run from the repository root with: python scripts/verify_live_voltage_misfire_fix.py
"""
from pathlib import Path
import sys
import re

ROOT = Path(__file__).resolve().parents[1]

def read(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")

repo = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
mode01 = read("app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt")
mode22 = read("app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt")
pid_model = read("app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt")
reading_model = read("app/src/main/java/com/vortex800/dash/model/SensorReading.kt")
dtc = read("app/src/main/java/com/vortex800/dash/obd/DtcResponseParser.kt")
misfire = read("app/src/main/java/com/vortex800/dash/obd/GmMisfireDiagnostics.kt")
logger = read("app/src/main/java/com/vortex800/dash/logging/TripCsvLogger.kt")
ui = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
gauges = read("app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt")
mode01_tests = read("app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt")
mode22_tests = read("app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt")
dtc_tests = read("app/src/test/java/com/vortex800/dash/obd/DtcResponseParserTest.kt")
csv_tests = read("app/src/test/java/com/vortex800/dash/logging/TripCsvFormatterTest.kt")
checks: list[tuple[str, bool]] = []

def check(name: str, passed: bool) -> None:
    checks.append((name, bool(passed)))
    print(f"{'PASS' if passed else 'FAIL'}: {name}")

# Preserved initialization, serialization, and recovery.
handshake_start = repo.find("private suspend fun initializeVpWInRequiredOrder()")
handshake_end = repo.find("/** Explicitly enable desk simulation.", handshake_start)
handshake = repo[handshake_start:handshake_end] if handshake_start >= 0 and handshake_end > handshake_start else ""
handshake_commands = ["ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)"]
positions = [handshake.find(c) for c in handshake_commands]
check("Original four-step VPW handshake order is preserved", all(p >= 0 for p in positions) and positions == sorted(positions))
check("No CAN/autodetect handshake fallback was added", "ObdProtocols.AUTO" not in handshake and "ISO_15765" not in handshake)
check("All standard and raw commands share serialization and 50 ms cooldown", "commandMutex.withLock" in repo and "MIN_INTER_COMMAND_DELAY_MS = 50L" in repo and "MIN_INTER_COMMAND_DELAY_MS - (SystemClock.elapsedRealtime() - last)" in repo)
check("Automatic reconnect remains bounded and can be disabled", "RECONNECT_BACKOFF_MS" in repo and "mutableAutoReconnect.value" in repo)
check("Lost transport clears numeric data and records error context", "value = null" in repo and 'errorMessage = "Connection lost: ${describeError(error)}"' in repo)

# Standard Mode 01 formulas and strict request-response association.
check("Fuel trim PID definitions follow 06 STFT B1, 07 LTFT B1, 08 STFT B2, 09 LTFT B2", all(x in pid_model for x in [
    'SHORT_TERM_FUEL_TRIM(0x06', 'LONG_TERM_FUEL_TRIM(0x07', 'SHORT_TERM_FUEL_TRIM_BANK_2(0x08', 'LONG_TERM_FUEL_TRIM_BANK_2(0x09']))
check("Fuel trim formula is the SAE A-minus-128 conversion", "(a - 128.0) * 100.0 / 128.0" in mode01)
check("MAF PID 0110 formula is (256A+B)/100", "PidType.MAF -> (a * 256.0 + b) / 100.0" in mode01)
check("TPS PID 0111 formula is A*100/255", "PidType.THROTTLE_POSITION, PidType.FUEL_LEVEL -> a * 100.0 / 255.0" in mode01)
check("RPM PID 010C formula is (256A+B)/4", "PidType.RPM -> (a * 256.0 + b) / 4.0" in mode01)
check("Mode 01 frame parser requires the exact requested service/PID", 'val marker = "41$pidHex"' in mode01 and "positivePidAtStart != marker" in mode01)
check("Mode 01 parser rejects truncated and extra payload bytes", "remainder != expectedHex" in mode01 and "prefixLength !in setOf(0, 6)" in mode01)
check("Malformed raw Mode 01 and adapter-voltage replies are not rescued by normalized processedValue", "Mode01ValueDecoder.decode(type, response.value)" in mode01 and "Mode01ValueDecoder.decode(type, response.processedValue)" not in mode01 and "ElmAdapterVoltageDecoder.decode(response.value)" in mode01 and "ElmAdapterVoltageDecoder.decode(response.processedValue)" not in mode01)
check("Mixed NO DATA/negative replies cannot coexist with a valid value", "normalizedLine == \"ERROR\"" in mode01 and "normalizedLine.startsWith(\"7F01\", true)" in mode01 and ") return null" in mode01)
check("Mode 01 negative responses distinguish explicit unsupported PIDs", "isExplicitlyUnsupportedMode01Response" in repo and 'Regex("7F01(?:11|12|31)")' in repo)
check("Mode 01 test vectors cover min/mid/max, trims, MAF, TPS, mismatched, malformed, and truncated frames", all(x in mode01_tests for x in ["fuelTrimPidsMapToCorrectBanks", "decodesMafAndThrottlePosition", "rejectsMalformedTruncatedMismatchedAndAmbiguousFrames"]))
check("O2 B1S1/B2S1 PIDs use 0114/0118 and standard A*0.005 V decoding", all(x in mode01 for x in ["O2_VOLTAGE_B1S1", "O2_VOLTAGE_B2S1", "a / 200.0"]))
check("O2 voltage tests cover 0.450 V, 0.100 V, NO DATA, short, malformed and mismatched frames", all(x in mode01_tests for x in ["decodesO2SensorVoltagesWithStandardMode01Scale", '"41 14 5A FF"', '"41 18 14 FF"']))

# GM Mode 22: verified identifier set, exact formatting, no guessed conversions.
check("GM voltage DID 1141 and scale /10 are defined", "IGNITION_1_VOLTAGE = 0x1141" in mode22 and "PidType.VOLTAGE -> a / 10.0" in mode22)
check("Current-window total misfire DID 1200 is the only normal-polled total", "TOTAL_MISFIRES = 0x1200" in mode22 and "PidType.TOTAL_MISFIRES -> listOf(TOTAL_MISFIRES)" in mode22)
check("Cylinder DIDs are ordered 1206,1205,1207,1208,11EA–11ED", "0x1206, 0x1205, 0x1207, 0x1208" in mode22 and all(x in mode22 for x in ["0x11EA", "0x11EB", "0x11EC", "0x11ED"]))
check("P01 Mode 22 request uses physical VPW header and single-response suffix", 'executeRawAdapterCommandLocked("ATSH6C10F1")' in repo and 'executeRawAdapterCommandLocked("22${didHex}01")' in repo)
check("Functional OBD header is restored after enhanced transaction", 'executeRawAdapterCommandLocked("ATSH686AF1")' in repo and "withContext(NonCancellable)" in repo)
check("Header restoration is attempted even after a malformed/rejected physical-header acknowledgement", "physicalHeaderSelectionAttempted = true" in repo and "if (physicalHeaderSelectionAttempted)" in repo and "GM Mode 22 header restore failed" in repo)
check("GM enhanced response requires service 62, exact DID, one data byte and target VPW reply header", 'val positiveMarker = "62$didHex"' in mode22 and 'line.substring(0, index) != "6CF110"' in mode22 and "tail.length != 2" in mode22)
check("GM Mode 22 parser rejects negative, malformed, duplicate, and mismatched positive frames", "line.startsWith(\"7F22\")" in mode22 and "anyPositiveMarker != positiveMarker" in mode22 and "frames.size != 1" in mode22)
check("Knock-retard 11A6 has the documented 22.5/256 conversion", "KNOCK_RETARD_VPW = 0x11A6" in mode22 and "(22.5 * a) / 256.0" in mode22)
check("Unverified transmission-temperature and oil-pressure scales are not requested", "PidType.ENGINE_OIL_PRESSURE, PidType.TRANS_FLUID_TEMP -> emptyList()" in mode22 and "No verified GM P01 DID/conversion" in repo)
check("Unknown 11BD transmission-temperature fallback and unverified 125D knock fallback are absent", "0x11BD" not in mode22 and "0x125D" not in mode22)
check("Explicit cylinder scan exists and ordinary polling never sums cylinder counters", "readGmMisfireDiagnostics" in repo and "currentMisfireCylinderDids.forEachIndexed" in repo and "sumOf" not in repo and "pollTotalMisfires" not in repo)
check("Mode 22 tests cover verified formula, correct cylinder map and disabled unverified scales", all(x in mode22_tests for x in ["primaryCurrentWindowMisfireCounter", "unverifiedTransmissionTemperatureAndOilPressure", "knockRetardUsesTheDefinedP01Scale"]))
check("Misfire CSV export test rejects non-VALID counts even if a value is present", "misfireCsvNeverPublishesCounterWhenStatusIsNotValid" in mode22_tests and "total.value?.takeIf { total.status == EnhancedDataStatus.VALID }" in misfire and "item.value?.takeIf { item.status == EnhancedDataStatus.VALID }" in misfire)

# DTC semantics and explicit clear action.
check("Stored/pending/permanent DTCs use Mode 03/07/0A separately", "DtcCategory.values()" in repo and all(x in dtc for x in ['STORED("03", "43"', 'PENDING("07", "47"', 'PERMANENT("0A", "4A"']))
check("DTC parser preserves P0300–P0308 descriptions and unknown raw codes", all(f'"P030{i}"' in dtc for i in range(9)) and "Description unavailable" in dtc)
check("DTC results distinguish successful empty, NO DATA, unsupported and malformed responses", all(x in dtc for x in ["DtcQueryStatus.SUCCESS", "DtcQueryStatus.NO_DATA", "DtcQueryStatus.UNSUPPORTED", "DtcQueryStatus.ERROR"]))
check("DTC parser deduplicates multiple codes and rejects a different service response", "putIfAbsent" in dtc and "Response contained DTC service" in dtc)
check("Code clear is only behind an explicit confirmation dialog", 'Clear diagnostic trouble codes?' in ui and 'Text("Send Mode 04")' in ui and "repository.clearTroubleCodes()" in ui)
check("Mode 04 clear is never triggered by startup or an automatic scan", "Clear diagnostic trouble codes?" in ui and "repository.clearTroubleCodes()" in ui and "clearTroubleCodes()" not in repo[repo.find("private fun startPolling") : repo.find("/** Reads one standard PID")])
check("DTC parser tests include positive empty vs NO DATA, multiple, malformed, and unknown responses", all(x in dtc_tests for x in ["parsesMultipleStoredCodes", "EmptyPositiveResponseSeparatelyFromNoData", "negativeMalformedTruncatedAndEmptyResponses"]))
check("DTC parser rejects a mixed positive frame and NO DATA status", "hasPositiveOrNegativeDtcFrame" in dtc and "Response mixed a DTC frame" in dtc and '"43 03 00\\nNO DATA"' in dtc_tests)

# Data freshness, UI errors and CSV fidelity.
check("Sensor readings retain last-success time, status, raw response and reason", all(x in reading_model for x in ["lastSuccessfulTimestampEpochMillis", "status: SensorStatus", "rawResponse: String?", "errorMessage: String?"]))
check("Gauges visibly label unsupported/no-data/error and include a diagnostic reason", all(x in gauges for x in ['"No data"', '"Unsupported"', '"Error"', "displayReading.errorMessage.take(112)"]))
check("Trip CSV retains ISO/elapsed/PID-leading columns and appends status/source/age/raw/error fields", all(x in logger for x in ["ISO_Timestamp", "Elapsed_Sec", "${pid.name}_Status", "${pid.name}_Source", "${pid.name}_Last_Success_ISO", "${pid.name}_Raw_Response", "${pid.name}_Error"]))
check("CSV explicitly writes No data and avoids exporting invalid numeric values", 'else "No data"' in logger and "SensorStatus.VALID.name" in logger and "numericValue.isFinite()" in logger)
check("CSV essential telemetry includes RPM, speed, coolant, TPS, both trims, MAF, voltage, and misfire total", "REQUIRED_TELEMETRY_PIDS" in logger and all(x in logger for x in ["PidType.RPM", "PidType.THROTTLE_POSITION", "PidType.SHORT_TERM_FUEL_TRIM_BANK_2", "PidType.LONG_TERM_FUEL_TRIM_BANK_2", "PidType.MAF", "PidType.TOTAL_MISFIRES"]))
check("CSV formatter reserves stored/pending/permanent DTC and cylinder counter fields", all(x in logger for x in ['listOf("stored", "pending", "permanent")', 'put("gm_misfire_scan_status"', 'for (cylinder in 1..8)', '"${key}_count"']))
check("Elapsed time is computed from monotonic nanoTime milliseconds, ISO stamps from epoch time", "System.nanoTime() / 1_000_000L" in logger and "DateTimeFormatter.ISO_INSTANT" in logger)
check("Real recording requests mandatory telemetry independent of visible widgets", "setAdditionalPollPids(TripCsvLogger.REQUIRED_TELEMETRY_PIDS.toSet())" in ui and "isPidRequiredForPolling(pid)" in repo)
check("CSV formatter tests assert schema, missing data, raw replies, and errors", all(x in csv_tests for x in ["RPM_Raw_Response", "RPM_Error", "No data", "No verified DID or scale"]))

# Mode 06 is not falsely labeled; external design review is documented.
check("Mode 06 remains explicitly unverified and no invented test mapping exists", "Mode 06: not decoded" in misfire and "Mode06" not in repo)
check("Misfire scans are manual and per-cylinder DIDs are absent from ordinary poll loop", "Read GM Misfire Counters" in ui and "readGmMisfireDiagnostics()" in ui and "currentMisfireCylinderDids" not in repo[repo.find("private fun startPolling") : repo.find("private suspend fun pollPid")])

failed = [name for name, ok in checks if not ok]
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
if failed:
    sys.exit(1)
