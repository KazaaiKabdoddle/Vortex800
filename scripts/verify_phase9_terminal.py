#!/usr/bin/env python3
"""Static regression checks for Phase 9 Terminal / VPW sniffer additions."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
repo = (ROOT / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt").read_text()
app = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text()
terminal = (ROOT / "app/src/main/java/com/vortex800/dash/ui/TerminalScreen.kt").read_text()
readme = (ROOT / "README.md").read_text()
notes = (ROOT / "docs/RELEASE_NOTES_v1.0.0.md").read_text()

checks = {
    "terminal destination added with compact label": 'TERMINAL("Terminal", "TERM", "Term")' in app,
    "terminal screen routed": 'MainDestination.TERMINAL -> TerminalScreen(repository = repository)' in app,
    "five destinations enumerated": all(x in app for x in ['DASHBOARD("Dashboard"', 'CONNECTION("Connection"', 'DIAGNOSTICS("DTC Diagnostics"', 'GRAPHS("Graphs"', 'TERMINAL("Terminal"']),
    "traffic buffer capped at 500": 'MAX_TERMINAL_FRAMES = 500' in repo and 'takeLast(MAX_TERMINAL_FRAMES)' in repo,
    "millisecond timestamps": 'HH:mm:ss.SSS' in repo,
    "source tags BT WIFI SIM": all(x in repo for x in ['"WIFI"', '"BT"', '"SIM"']),
    "background tap defaults off": 'MutableStateFlow(false)' in repo and 'setTapBackgroundPolling' in repo,
    "manual commands use command mutex": 'commandMutex.withLock { executeRawAdapterCommandLocked(normalized) }' in repo,
    "50 ms cooldown retained": 'const val MIN_INTER_COMMAND_DELAY_MS = 50L' in repo,
    "ATMA monitor uses ATH1 and ATH0": all(x in repo for x in ['executeRawAdapterCommandLocked("ATH1")', 'transmitRawAdapterCommandLocked("ATMA")', 'executeRawAdapterCommandLocked("ATH0")']),
    "polling pauses for terminal": 'if (terminalPauseRequested) { delay(25L); continue }' in repo,
    "document picker export": 'ActivityResultContracts.CreateDocument("text/plain")' in terminal,
    "capture filename format": 'Vortex800_VPW_Capture_${timestampName}.txt' in terminal,
    "quick probe catalog contains all requested commands": all(x in terminal for x in [
        'QuickProbeItem("ATRV"', 'QuickProbeItem("ATDP"', 'QuickProbeItem("ATH1"', 'QuickProbeItem("ATH0"',
        'QuickProbeItem("ATSH 6C 10 F1"', 'QuickProbeItem("ATSH 68 6A F1"',
        'QuickProbeItem("0100"', 'QuickProbeItem("0120"', 'QuickProbeItem("0140"', 'QuickProbeItem("0101"',
        'QuickProbeItem("0105"', 'QuickProbeItem("0106"', 'QuickProbeItem("0107"', 'QuickProbeItem("0108"',
        'QuickProbeItem("0109"', 'QuickProbeItem("010C"', 'QuickProbeItem("010D"', 'QuickProbeItem("010E"',
        'QuickProbeItem("0110"', 'QuickProbeItem("0111"', 'QuickProbeItem("0114"', 'QuickProbeItem("0118"',
        'QuickProbeItem("0142"', 'QuickProbeItem("22 11 41 01"', 'QuickProbeItem("22 11 A6 01"',
        'QuickProbeItem("22 19 40 01"', 'QuickProbeItem("22 11 5C 01"', 'QuickProbeItem("22 12 00 01"',
        'QuickProbeItem("22 12 06 01"', 'QuickProbeItem("22 12 05 01"',
        'QuickProbeItem("012C"', 'QuickProbeItem("012D"',
        'QuickProbeItem("22 11 B4 01"', 'QuickProbeItem("22 11 BD 01"',
    ]),
    "probe catalog has categories, descriptions and header warnings": all(x in terminal for x in ['Adapter & Headers', 'Mode 01 Sensors', 'GM P01 Mode 22', 'probe.description', 'HEADER CHANGE']),
    "probe catalog opens from send row": 'Browse Quick Probes (${quickProbes.size})' in terminal and 'ModalBottomSheet' in terminal,
    "LM7 hardware notes and guided sequence present": all(x in terminal for x in [
        '2000 5.3L LM7 Hardware Notes & P0300 / Injector Check',
        'Cable Throttle (0111 TPS)', 'Gas Injector Health (No Diesel Balance Rates)',
        'Linear EGR Valve (012C / 012D)', 'Run P0300 / Injector / EGR Sequence',
        'listOf("0111", "0106", "0107", "0108", "0109", "0114", "0118", "012C", "012D")',
        'repository.sendTerminalCommand(raw)',
    ]),
    "all five nav items use material icons": all(x in app for x in ['Icons.Rounded.Speed', 'Icons.Rounded.BluetoothConnected', 'Icons.Rounded.Warning', 'Icons.AutoMirrored.Rounded.ShowChart', 'Icons.Rounded.Code']),
    "short non-wrapping nav labels": all(x in app for x in ['DASHBOARD("Dashboard", "DASH", "Dash")', 'CONNECTION("Connection", "LINK", "Link")', 'DIAGNOSTICS("DTC Diagnostics", "DTC", "DTCs")', 'GRAPHS("Graphs", "GRAPHS", "Graphs")', 'TERMINAL("Terminal", "TERM", "Term")', 'maxLines = 1, softWrap = false']),
    "phase 9 documented": 'Phase 9' in notes and 'Phase 9' in readme,
    "required VPW initialization order unchanged": all(x in repo for x in ['executeCommand { connection -> connection.run(ResetAdapterCommand()) }', 'executeCommand { connection -> connection.run(SetEchoCommand(Switcher.OFF)) }', 'executeCommand { connection -> connection.run(SetLineFeedCommand(Switcher.OFF)) }', 'executeCommand { connection -> connection.run(SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW))']),
}
failed = [name for name, passed in checks.items() if not passed]
for name, passed in checks.items():
    print(f"{'PASS' if passed else 'FAIL'}: {name}")
if failed:
    raise SystemExit(f"{len(failed)} Phase 9 static check(s) failed: {', '.join(failed)}")
print(f"All {len(checks)} Phase 9 static checks passed.")
