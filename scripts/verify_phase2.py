#!/usr/bin/env python3
"""Static requirement checks for the Vortex800 Phase 2 source tree.

This script deliberately does not claim to replace Gradle compilation or hardware testing.
Run from the project root with: python scripts/verify_phase2.py
"""
from pathlib import Path
import re
import sys
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
checks: list[tuple[str, bool]] = []

def check(name: str, ok: bool) -> None:
    checks.append((name, bool(ok)))

def read(relative: str) -> str:
    return (ROOT / relative).read_text(encoding="utf-8")

app_gradle = read("app/build.gradle.kts")
settings = read("settings.gradle.kts")
manifest = read("app/src/main/AndroidManifest.xml")
repository = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
manager = read("app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt")
decoder = read("app/src/main/java/com/vortex800/dash/obd/Mode01PidCommand.kt")
ui = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")

# App identity.
check("Gradle namespace is com.vortex800.dash", 'namespace = "com.vortex800.dash"' in app_gradle)
check("applicationId is com.vortex800.dash", 'applicationId = "com.vortex800.dash"' in app_gradle)
check("root project is Vortex800", 'rootProject.name = "Vortex800"' in settings)
check("launcher label resolves to Vortex800", 'android:label="@string/app_name"' in manifest and '<string name="app_name">Vortex800</string>' in read("app/src/main/res/values/strings.xml"))
check("Vortex800 theme is referenced and defined", '@style/Vortex800Theme' in manifest and 'name="Vortex800Theme"' in read("app/src/main/res/values/styles.xml"))
check("modern Bluetooth permissions are declared", 'android.permission.BLUETOOTH_CONNECT' in manifest and 'android.permission.BLUETOOTH_SCAN' in manifest)

# Source/test package declarations and matching paths.
kt_files = list((ROOT / "app/src/main/java").rglob("*.kt")) + list((ROOT / "app/src/test/java").rglob("*.kt"))
old_packages = [str(p.relative_to(ROOT)) for p in kt_files if re.search(r"\bpackage\s+com\.trailcore\b", p.read_text(encoding="utf-8"))]
check("no legacy com.trailcore Kotlin packages", not old_packages)
wrong_paths = []
for p in kt_files:
    expected_root = (ROOT / "app/src/test/java") if "src/test/java" in str(p) else (ROOT / "app/src/main/java")
    rel = p.relative_to(expected_root).with_suffix("")
    expected = ".".join(rel.parts[:-1])
    m = re.search(r"^package\s+([\w.]+)", p.read_text(encoding="utf-8"), flags=re.MULTILINE)
    if not m or m.group(1) != expected:
        wrong_paths.append((str(p.relative_to(ROOT)), expected, m.group(1) if m else None))
check("all Kotlin source/test package declarations match paths", not wrong_paths)

# Exact protocol command sequence.
start = repository.index("private suspend fun initializeVpWInRequiredOrder()")
end = repository.index("/** Explicitly enable desk simulation.", start)
handshake = repository[start:end]
commands = ["ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)"]
positions = [handshake.find(command) for command in commands]
check("strict four-command J1850 VPW handshake order", all(pos >= 0 for pos in positions) and positions == sorted(positions))
check("no CAN/autodetect fallback in repository", "ObdProtocols.AUTO" not in repository and "ISO_15765" not in repository and "CAN" not in handshake)
check("50 ms inter-command cooldown is configured", "MIN_INTER_COMMAND_DELAY_MS = 50L" in repository and "MIN_INTER_COMMAND_DELAY_MS -" in repository)
check("commands run on Dispatchers.IO", "withContext(Dispatchers.IO)" in repository and "ObdDeviceConnection(tappedInput, tappedOutput, Dispatchers.IO)" in repository)

# Transport, flows, polling, simulator, and DTC safety.
check("Bluetooth SPP UUID is correct", '00001101-0000-1000-8000-00805F9B34FB' in manager)
check("Wi-Fi TCP defaults are correct", 'DEFAULT_WIFI_HOST = "192.168.0.10"' in manager and "DEFAULT_WIFI_PORT = 35000" in manager)
check("permission checks include Connect and Scan", "Manifest.permission.BLUETOOTH_CONNECT" in manager and "Manifest.permission.BLUETOOTH_SCAN" in manager and "checkSelfPermission" in manager)
check("per-PID StateFlow map is exposed", "Map<PidType, StateFlow<SensorReading>>" in repository)
check("active widget PID polling and just-before-TX recheck exist", "mutableActiveWidgets.value.map { it.pidType } + mutableAdditionalPollPids.value" in repository and "isPidRequiredForPolling(pid)" in repository)
check("simulator emits every enum PID", "PidType.values().forEach { pid ->" in manager and "ReadingSource.SIMULATOR" in manager)
check("stored DTC and Mode 04 commands are exposed", "TroubleCodesCommand()" in repository and "ResetTroubleCodesCommand()" in repository)
check("DTC methods reject simulator mode", 'current.transportName != "Simulator Mode"' in repository)
check("app has top-bar simulator, paired Bluetooth list, Wi-Fi, and auto-reconnect controls", 'Text("SIMULATOR"' in ui and "Load paired adapters" in ui and "Connect Wi-Fi TCP" in ui and "Auto-Reconnect on Drop" in ui)
check("no-data values are not fabricated", "SensorStatus.NO_DATA" in repository and '"No data"' in read("app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt"))

# PID enum and parser coverage.
widget = read("app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt")
pid_enum = widget.split("enum class PidType(", 1)[1].split("\n}", 1)[0]
pid_names = re.findall(r"^\s*([A-Z][A-Z0-9_]+)\(0x", pid_enum, flags=re.MULTILINE)
missing_decoder = [name for name in pid_names if f"PidType.{name}" not in decoder]
check(f"decoder references every Phase 1 PID ({len(pid_names)} enum entries)", not missing_decoder and len(pid_names) >= 15)
check("Commanded EGR and EGR Error are Mode 01 PIDs 2C/2D", 'COMMANDED_EGR(0x2C, "Commanded EGR", "%")' in widget and 'EGR_ERROR(0x2D, "EGR Error", "%")' in widget)
check("EGR PID formulas and no-data handling are present", "PidType.COMMANDED_EGR -> a * 100.0 / 255.0" in decoder and "PidType.EGR_ERROR -> (a - 128.0) * 100.0 / 128.0" in decoder and '"7F01"' in decoder)
check("decoder unit test file exists", (ROOT / "app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt").exists())

# Parse XML and TOML; a structural check, not a Gradle build.
try:
    ET.parse(ROOT / "app/src/main/AndroidManifest.xml")
    ET.parse(ROOT / "app/src/main/res/values/styles.xml")
    ET.parse(ROOT / "app/src/main/res/values/strings.xml")
    xml_ok = True
except ET.ParseError:
    xml_ok = False
check("manifest and resource XML parse", xml_ok)
try:
    tomllib.loads(read("gradle/libs.versions.toml"))
    toml_ok = True
except tomllib.TOMLDecodeError:
    toml_ok = False
check("version catalog TOML parses", toml_ok)

failed = [name for name, ok in checks if not ok]
for name, ok in checks:
    print(f"{'PASS' if ok else 'FAIL'}: {name}")
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
if failed:
    sys.exit(1)
