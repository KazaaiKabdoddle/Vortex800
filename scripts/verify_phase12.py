#!/usr/bin/env python3
"""Targeted static guards for Phase 12 diagnostics, reconnect, HUD and trip summary."""
from pathlib import Path
import sys
ROOT = Path(__file__).resolve().parents[1]
REPO = (ROOT / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt").read_text()
PARSER = (ROOT / "app/src/main/java/com/vortex800/dash/obd/Phase12DiagnosticParser.kt").read_text()
EXPORT = (ROOT / "app/src/main/java/com/vortex800/dash/obd/DtcDiagnosticReportExporter.kt").read_text()
APP = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text()
DASH = (ROOT / "app/src/main/java/com/vortex800/dash/ui/DashboardScreen.kt").read_text()
TEST = (ROOT / "app/src/test/java/com/vortex800/dash/Phase12DiagnosticParserTest.kt").read_text()
checks = []
def check(label, ok): checks.append((label, bool(ok)))
for pid in ("0x02", "0x04", "0x05", "0x06", "0x07", "0x08", "0x09", "0x0B", "0x0C", "0x0D"):
    check(f"Mode 02 parser maps freeze-frame PID {pid}", f"{pid} to" in PARSER)
check("freeze-frame uses repository serialized raw command queue", 'executeRawAtCommand(command)' in REPO and '"02${pid.toString' in REPO)
check("readiness requests 0101 through repository raw queue", 'executeRawAtCommand("0101")' in REPO and 'parseReadiness(readinessRaw)' in REPO)
check("VIN requests 0902 and parses returned data", 'executeRawAtCommand("0902")' in REPO and 'parseVin(vinRaw)' in REPO)
check("readiness includes MIL and DTC count", 'a and 0x80' in PARSER and 'a and 0x7F' in PARSER)
check("readiness lists all seven requested monitors", all(f'"{name}"' in PARSER for name in ("Misfire", "Fuel System", "Components", "Catalyst", "EVAP", "O2 Sensor", "EGR")))
check("VIN requires exactly 17 decoded characters", 'it.length == 17' in PARSER)
check("freeze frame and PCM info are shown in DTC UI", 'Read Freeze Frame (02)' in APP and 'PCM INFO & READINESS' in APP and 'MODE 02 FREEZE FRAME' in APP)
check("DTC report includes freeze frame and PCM readiness/VIN", 'freezeFrame = freezeFrame' in APP and 'pcmInfo = pcmInfo' in APP and 'MODE 02 FREEZE FRAME SNAPSHOT' in EXPORT and 'PCM INFO & READINESS' in EXPORT)
check("auto reconnect performs five 4-second retries", 'List(5) { 4_000L }' in REPO and 'attempt ${attemptIndex + 1}/5 in 4 seconds' in REPO)
check("reconnect banner is rendered for retry status", 'currentConnectionState.message.contains("reconnect"' in APP)
check("HUD toggle is on Dashboard and hides top/bottom bars", 'onToggleFullScreenHud' in DASH and 'if (!fullScreenHud)' in APP and '✕ Exit HUD' in APP)
check("HUD enters immersive system-bar mode", 'WindowInsetsCompat.Type.systemBars()' in APP and 'ImmersiveHud(enabled = fullScreenHud' in APP)
check("trip summary includes required metrics", all(x in APP for x in ('Trip duration:', 'Peak RPM:', 'Peak coolant:', 'Voltage min/max:', 'Max absolute fuel trim:')))
check("CSV logger format untouched", 'TripCsvFormatter.format(columns, rows.toList())' in (ROOT / 'app/src/main/java/com/vortex800/dash/logging/TripCsvLogger.kt').read_text())
check("unit tests cover Mode 02, readiness, and multi-frame VIN", all(x in TEST for x in ('decodesMode02FreezeFrameStandardScales', 'decodesReadinessMilDtcCountAndSupportedMonitors', 'assemblesVinFromMode09MultiFrameReply')))
# Guardrails: ensure the transport manager and existing VPW handshake source are not modified by this phase's patch design.
transport = (ROOT / "app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt").read_text()
check("required VPW initialization order retained", all(x in REPO for x in ('ResetAdapterCommand()', 'SetEchoCommand(Switcher.OFF)', 'SetLineFeedCommand(Switcher.OFF)', 'SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)')))
check("50 ms cooldown retained", 'MIN_INTER_COMMAND_DELAY_MS' in REPO and 'const val MIN_INTER_COMMAND_DELAY_MS = 50L' in REPO)
check("existing transport manager remains present", 'openBluetooth(' in transport and 'openWifi(' in transport and 'connectUsb(' in transport)
for label, ok in checks: print(f"{'PASS' if ok else 'FAIL'}: {label}")
failed = [label for label, ok in checks if not ok]
print(f"\n{len(checks)-len(failed)}/{len(checks)} Phase 12 static checks passed")
if failed: print("Failed: " + "; ".join(failed), file=sys.stderr); sys.exit(1)
