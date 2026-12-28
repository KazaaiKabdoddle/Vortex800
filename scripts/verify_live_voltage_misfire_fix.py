#!/usr/bin/env python3
"""Targeted static regression checks for real voltage and GM VPW enhanced readings.

Run from the repository root with: python scripts/verify_live_voltage_misfire_fix.py
These checks do not replace Gradle/JUnit or physical adapter/PCM testing.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
repo = (ROOT / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt").read_text(encoding="utf-8")
mode01 = (ROOT / "app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt").read_text(encoding="utf-8")
mode22 = (ROOT / "app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt").read_text(encoding="utf-8")
mode01_tests = (ROOT / "app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt").read_text(encoding="utf-8")
mode22_tests = (ROOT / "app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt").read_text(encoding="utf-8")
checks: list[tuple[str, bool]] = []


def check(name: str, passed: bool) -> None:
    checks.append((name, bool(passed)))
    print(f"{'PASS' if passed else 'FAIL'}: {name}")


# Standard voltage, session capability cache, GM ignition-voltage fallback and direct ATRV.
voltage_start = repo.find("private suspend fun pollVoltageWithAdapterFallback()")
voltage_end = repo.find("private suspend fun pollTotalMisfires()", voltage_start)
voltage = repo[voltage_start:voltage_end] if voltage_start >= 0 and voltage_end > voltage_start else ""
check("Voltage has a dedicated fallback polling path", bool(voltage))
check("Mode 01 PID 0142 is attempted before GM Mode 22 and ATRV", voltage.find("Mode01PidCommand(pid)") >= 0 and voltage.find("GmMode22Dids.IGNITION_1_VOLTAGE") > voltage.find("Mode01PidCommand(pid)") and voltage.find('executeRawAtCommand("ATRV")') > voltage.find("GmMode22Dids.IGNITION_1_VOLTAGE"))
check("Mode 01 voltage query is skipped after its session unsupported flag is set", "if (!mode01VoltageUnsupported)" in voltage and "mode01VoltageUnsupported = true" in voltage)
check("Mode 22 ignition voltage fallback is skipped after its session unsupported flag is set", "if (!mode22VoltageUnsupported)" in voltage and "mode22VoltageUnsupported = true" in voltage)
check("unsupported 0142 cache recognizes NO DATA and 7F 01 12", 'compact.contains("NODATA")' in repo and 'compact.contains("7F0112")' in repo)
check("unsupported Mode 22 cache recognizes NO DATA and 7F 22 negative replies", 'compact.contains("NODATA") || compact.contains("7F22")' in repo)
check("voltage capability flags reset for each new adapter/PCM session", "private fun resetSessionCapabilities()" in repo and "mode01VoltageUnsupported = false" in repo and "mode22VoltageUnsupported = false" in repo)
check("Mode 22 voltage fallback uses DID 221141", "const val IGNITION_1_VOLTAGE = 0x1141" in mode22 and "GmMode22Dids.IGNITION_1_VOLTAGE" in voltage)
check("ignition-1 voltage formula is A divided by 10", "PidType.VOLTAGE -> firstByte / 10.0" in mode22)
check("voltage values are range-checked between 5 and 20 volts", "value in MIN_VALID_VOLTAGE..MAX_VALID_VOLTAGE" in repo and "private const val MIN_VALID_VOLTAGE = 5.0" in repo and "private const val MAX_VALID_VOLTAGE = 20.0" in repo)
check("valid PCM voltage publishes the real sensor reading", "publishValue(pid, requireNotNull(voltage), lastRawResponse)" in voltage)
check("valid ATRV voltage publishes raw reply and real sensor reading", "publishValue(pid, requireNotNull(voltage), rawResponse)" in voltage and "ElmAdapterVoltageDecoder.decode(rawResponse)" in voltage)

# Base ObdCommand and raw transport path: exact ATRV bytes, ASCII-safe handling, no hex parser.
check("ELM adapter voltage command opts out of base ObdCommand hex-digit check", "override val skipDigitCheck: Boolean = true" in mode01)
check("library-compatible AT command handler parses original raw ASCII response", "ElmAdapterVoltageDecoder.decode(response.value)" in mode01)
raw_at_start = repo.find("private suspend fun executeRawAtCommand")
raw_at_end = repo.find("private fun isUnsupportedMode01VoltageResponse", raw_at_start)
raw_at = repo[raw_at_start:raw_at_end] if raw_at_start >= 0 and raw_at_end > raw_at_start else ""
check("live ATRV bypasses ObdCommand rawCommand space insertion", "executeRawAtCommand(\"ATRV\")" in voltage and "ObdCommand.rawCommand inserts a" in repo)
check("literal ATRV is written to the open transport followed by carriage return", 'output.write((command + "\\r").toByteArray(Charsets.US_ASCII))' in raw_at and 'executeRawAtCommand("ATRV")' in voltage)
check("raw ATRV write shares commandMutex serialization", "commandMutex.withLock" in raw_at)
check("raw ATRV path enforces the same 50 ms inter-command cooldown", "MIN_INTER_COMMAND_DELAY_MS - (SystemClock.elapsedRealtime() - last)" in raw_at and "lastCommandCompletedAtMs = SystemClock.elapsedRealtime()" in raw_at)
check("raw ELM response is read as ASCII until prompt or bounded quiet timeout", "input.available() > 0" in repo and "PROMPT_CHAR_CODE" in repo and "ADAPTER_AT_TIMEOUT_MS" in repo and "ADAPTER_AT_QUIET_PERIOD_MS" in repo)
check("raw ATRV does not route decimal point or V through hexadecimal parser", "ElmAdapterVoltageDecoder.decode(rawResponse)" in voltage and "connection.run(ElmAdapterVoltageCommand()" not in voltage)
check("ATRV empty response is handled as no reading without synthetic voltage", "ELM adapter returned no response to $command" in repo and "publishNoData(pid, lastRawResponse)" in voltage)

# Multiline voltage parsing and decoder test coverage.
check("adapter decoder handles ATRV command echo with optional whitespace", "adapterCommandPattern" in mode01 and 'Regex("""^AT\\s*RV$"""' in mode01)
check("adapter decoder accepts V suffix with or without intervening whitespace", "explicitVoltagePattern" in mode01 and r"\s*V$" in mode01)
check("adapter decoder accepts a bare decimal voltage line", "bareVoltagePattern" in mode01)
check("adapter decoder scans individual response lines instead of requiring one-line payload", "split(Regex(\"[\\\\r\\\\n]+\"))" in mode01 and "for (rawLine in lines.asReversed())" in mode01)
check("adapter decoder ignores ELM prompt and command echo lines", ".replace('>', '\\n')" in mode01 and "adapterCommandPattern.matches(line)" in mode01)
check("adapter decoder rejects NO DATA and common AT errors", "errorPattern" in mode01 and "NO\\s*DATA" in mode01)
check("tests cover ATRV echo, CRLF multiline voltage, spaced V, and bare decimal", all(token in mode01_tests for token in (r'"ATRV\r12.3V\r>"', r'"ATRV\r\n14.5V\r\n>"', '"12.4 V"', '"12.4"', r'"ATRV\r11.9\r>"')))
check("tests verify skipDigitCheck for ASCII voltage reply", "command.skipDigitCheck" in mode01_tests)

# Total misfire primary DID and complete eight-cylinder fallback.
misfire_start = repo.find("private suspend fun pollTotalMisfires()")
misfire_end = repo.find("private suspend fun executeRawAtCommand", misfire_start)
misfire = repo[misfire_start:misfire_end] if misfire_start >= 0 and misfire_end > misfire_start else ""
check("total misfires queries primary DID 221200 first", "GmMode22Dids.TOTAL_MISFIRES" in misfire and "if (!totalMisfiresPrimaryUnsupported)" in misfire)
check("unsupported primary total-misfire DID is cached for the session", "totalMisfiresPrimaryUnsupported = true" in misfire and "totalMisfiresPrimaryUnsupported = false" in repo)
check("fallback enumerates all eight requested cylinder current-misfire DIDs", "currentMisfireCylinderDids" in misfire and "0x1205, 0x1206, 0x1207, 0x1208" in mode22 and "0x11EA, 0x11EB, 0x11EC, 0x11ED" in mode22)
check("each cylinder count is read through the serialized Mode 22 command queue", "executeCommand { connection ->" in misfire and "Mode22GmPidCommand(pid, did)" in misfire)
check("total misfires are published only when all eight counters are valid", "GmMisfireCountAggregator.sumCylinderCounts(cylinderCounts)" in misfire and "cylinderRawResponses.lastOrNull()" in misfire)
check("cylinder aggregator rejects missing, negative, non-finite, or incomplete sums", "counts.size != GmMode22Dids.currentMisfireCylinderDids.size" in mode22 and "it < 0.0" in mode22)
check("primary and eight-cylinder misfire DIDs decode unsigned A-byte counts with legacy word compatibility", "dataIdentifier == GmMode22Dids.TOTAL_MISFIRES -> firstByte.toDouble()" in mode22 and "dataIdentifier in GmMode22Dids.currentMisfireCylinderDids" in mode22 and "GmMode22Dids.isLegacyTotalMisfireDid(dataIdentifier) && payload.length >= 4" in mode22)
check("legacy one/two-byte total-misfire decode coverage remains", 'setOf(2, 4)' in mode22 and 'payload.substring(0, 4).toIntOrNull(16)?.toDouble()' in mode22)
check("tests cover 221200 and all eight cylinder DID sum", "0x1200" in mode22_tests and "GmMisfireCountAggregator.sumCylinderCounts(counts)" in mode22_tests and "36.0" in mode22_tests)
check("tests confirm incomplete cylinder data does not produce a partial total", "sumCylinderCounts(counts.dropLast(1))" in mode22_tests and "sumCylinderCounts(counts.dropLast(1) + null)" in mode22_tests)

# Pre-2005 VPW oil pressure, transmission temperature and knock retard formulas/order.
check("engine oil pressure tries VPW DID 22115C before CAN DID 221470", "listOf(ENGINE_OIL_PRESSURE_VPW, ENGINE_OIL_PRESSURE_CAN)" in mode22 and "const val ENGINE_OIL_PRESSURE_VPW = 0x115C" in mode22 and "const val ENGINE_OIL_PRESSURE_CAN = 0x1470" in mode22)
check("VPW oil pressure uses (A * 0.65) - 17.5 clamped at zero", "(firstByte * 0.65 - 17.5).coerceAtLeast(0.0)" in mode22)
check("transmission fluid temperature tries VPW DID 221940 first", "listOf(TRANS_FLUID_TEMP_VPW, TRANS_FLUID_TEMP_ALTERNATE)" in mode22 and "const val TRANS_FLUID_TEMP_VPW = 0x1940" in mode22)
check("VPW transmission fluid temperature uses A minus 40 Fahrenheit", "firstByte - 40.0" in mode22)
check("knock retard tries VPW DID 2211A6 before fallback 22125D", "listOf(KNOCK_RETARD_VPW, KNOCK_RETARD_ALTERNATE)" in mode22 and "0x11A6" in mode22 and "0x125D" in mode22)
check("VPW knock retard uses 22.5 times A divided by 256", "(22.5 * firstByte) / 256.0" in mode22)
check("alternate knock retard uses A divided by 16", "GmMode22Dids.KNOCK_RETARD_ALTERNATE -> firstByte / 16.0" in mode22)
check("unsupported generic Mode 22 DIDs are session-cached and skipped", "unsupportedMode22Dids" in repo and "if ((pid to did) in unsupportedMode22Dids) continue" in repo)
check("Mode 22 command admits ignition voltage and all eight misfire cylinder DIDs", "type == PidType.VOLTAGE" in mode22 and "GmMode22Dids.allows(type, dataIdentifier)" in mode22)
check("Mode 22 response decoder rejects negative 7F 22 replies", 'compact.contains("7F22")' in mode22)
check("Mode 22 handler preserves raw reply in invalid-response diagnostics", 'raw response [${response.value}]' in mode22)
check("tests cover VPW formulas, DID priority, and negative 7F 22 12/31", all(token in mode22_tests for token in ("0x115C", "0x1940", "0x11A6", "0x125D", "7F 22 12", "7F 22 31")))

# Carry forward the original 29 live-reading regression invariants with expectations
# updated for the literal ATRV transport path and the new DID fallback chain.
check("legacy invariant: voltage has a dedicated polling/fallback path", bool(voltage))
check("legacy invariant: standard 0142 precedes GM voltage and literal ATRV fallbacks", voltage.find("Mode01PidCommand(pid)") >= 0 and voltage.find("GmMode22Dids.IGNITION_1_VOLTAGE") > voltage.find("Mode01PidCommand(pid)") and voltage.find('executeRawAtCommand("ATRV")') > voltage.find("GmMode22Dids.IGNITION_1_VOLTAGE"))
check("legacy invariant: standard voltage request is serialized", "executeCommand { connection ->" in voltage and "connection.run(Mode01PidCommand(pid)" in voltage)
check("legacy invariant: literal ATRV shares the repository queue", "commandMutex.withLock" in raw_at and "executeRawAtCommand(" in voltage)
mode01_pos = voltage.find("Mode01PidCommand(pid)")
atrv_pos = voltage.find('executeRawAtCommand("ATRV")')
check("legacy invariant: active Voltage widget is checked before 0142", voltage.find("if (mutableActiveWidgets.value.none { it.pidType == pid }) return") >= 0 and voltage.find("if (mutableActiveWidgets.value.none { it.pidType == pid }) return") < mode01_pos)
check("legacy invariant: active Voltage widget is rechecked before ATRV", atrv_pos > 0 and voltage.rfind("if (mutableActiveWidgets.value.none { it.pidType == pid }) return", 0, atrv_pos) >= 0)
check("legacy invariant: unsupported/malformed replies fall through unless transport failed", "if (isTransportFailure(error)) throw error" in voltage and "mode01VoltageUnsupported = true" in voltage and "mode22VoltageUnsupported = true" in voltage)
check("legacy invariant: plausible PCM and adapter voltage use publishValue", "publishValue(pid, requireNotNull(voltage), lastRawResponse)" in voltage and "publishValue(pid, requireNotNull(voltage), rawResponse)" in voltage)
check("legacy invariant: no valid voltage source leaves the sensor NO DATA", "publishNoData(pid, lastRawResponse)" in voltage)
check("legacy invariant: voltage plausibility range prevents zero/garbage", "MIN_VALID_VOLTAGE..MAX_VALID_VOLTAGE" in repo and "private const val MIN_VALID_VOLTAGE = 5.0" in repo and "private const val MAX_VALID_VOLTAGE = 20.0" in repo)
check("legacy invariant: adapter command retains AT mode and RV PID identity", 'override val mode: String = "AT"' in mode01 and 'override val pid: String = "RV"' in mode01)
check("legacy invariant: adapter parser accepts V-suffixed readings", "explicitVoltagePattern" in mode01 and r"\s*V$" in mode01)
check("legacy invariant: adapter parser handles command echo and bare decimal", "adapterCommandPattern" in mode01 and "bareVoltagePattern" in mode01)
check("legacy invariant: adapter parser rejects NO DATA and error replies", "errorPattern" in mode01 and "NO\\s*DATA" in mode01)
check("legacy invariant: Mode 01 decoder rejects 7F 01 negative response", 'compact.contains("7F01")' in mode01)
check("legacy invariant: Mode 01 voltage supports two-byte payload-only form", "type == PidType.VOLTAGE && compact.length == 4" in mode01)
check("legacy invariant: voltage tests cover ATRV parsing and unsupported 0142", "unsupportedControlModuleVoltageIsRecognizedForAtrvFallback" in mode01_tests and "adapterVoltageDecoderAcceptsVUnitsBareValuesAndMultilineEchoReplies" in mode01_tests)
check("legacy invariant: Mode 22 decoder locates complete positive 62 plus DID marker", 'val marker = "62$didHex"' in mode22)
check("legacy invariant: Mode 22 command retries decoding from raw reply", "Mode22ValueDecoder.decode(type, dataIdentifier, response.value)" in mode22)
check("legacy invariant: payload-only misfire accepts one-byte and unsigned two-byte counts", 'if (type == PidType.TOTAL_MISFIRES) setOf(2, 4)' in mode22)
check("legacy invariant: Mode 22 negative responses are rejected", 'compact.contains("7F22")' in mode22)
check("legacy invariant: legacy two-byte misfire words remain unsigned hexadecimal", 'payload.substring(0, 4).toIntOrNull(16)?.toDouble()' in mode22)
check("legacy invariant: one-byte misfire counts remain unsigned A-byte values", "else {\n                        firstByte.toDouble()\n                    }" in mode22)
check("legacy invariant: zero and positive misfire payload tests remain", "assertEquals(0.0, Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES" in mode22_tests and '"00"' in mode22_tests and '"0000"' in mode22_tests)
check("legacy invariant: zero total misfires is accepted as valid data", "count >= 0.0" in misfire and "publishValue(pid, count, lastRawResponse)" in misfire)
check("legacy invariant: valid misfire totals publish to the per-PID StateFlow", "publishValue(pid, total," in misfire and "SensorStatus.VALID" in repo)
check("legacy invariant: Mode 22 primary/candidate DID polling remains present", "for (did in candidateDids)" in repo and "Mode22GmPidCommand(pid, did)" in repo and "GmMode22Dids.candidatesFor(pid)" in repo)

# Protected J1850 and command cadence invariants.
handshake_start = repo.find("private suspend fun initializeVpWInRequiredOrder()")
handshake_end = repo.find("/** Explicitly enable desk simulation.", handshake_start)
handshake = repo[handshake_start:handshake_end] if handshake_start >= 0 and handshake_end > handshake_start else ""
commands = ["ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)"]
positions = [handshake.find(cmd) for cmd in commands]
check("four-step SAE J1850 VPW handshake remains in exact order", all(pos >= 0 for pos in positions) and positions == sorted(positions))
check("50 ms command cooldown remains enforced", "const val MIN_INTER_COMMAND_DELAY_MS = 50L" in repo and "MIN_INTER_COMMAND_DELAY_MS - (SystemClock.elapsedRealtime() - last)" in repo)
check("standard and enhanced commands continue to use one serialized executeCommand path", "commandMutex.withLock" in repo and "action(connection)" in repo and "connection.run(Mode22GmPidCommand(pid, did)" in repo)
check("simulator readings remain separate from the real vehicle publishing path", "ReadingSource.SIMULATOR" in (ROOT / "app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt").read_text(encoding="utf-8") and "ReadingSource.VEHICLE" in repo)

failed = [name for name, passed in checks if not passed]
print(f"\n{len(checks) - len(failed)}/{len(checks)} live voltage/misfire checks passed")
if failed:
    print("Failed checks: " + "; ".join(failed), file=sys.stderr)
    raise SystemExit(1)
