#!/usr/bin/env python3
"""Static verification for Vortex800 Phase 4. This is not a substitute for Gradle/device tests."""
from pathlib import Path
import re
import sys
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
checks: list[tuple[str, bool]] = []

def check(name: str, ok: bool) -> None:
    checks.append((name, bool(ok)))

def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")

app_gradle = read("app/build.gradle.kts")
repository = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
widget_model = read("app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt")
mode22 = read("app/src/main/java/com/vortex800/dash/obd/Mode22GmPidCommand.kt")
manager = read("app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt")
logger = read("app/src/main/java/com/vortex800/dash/logging/TripCsvLogger.kt")
app_ui = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
alerts = read("app/src/main/java/com/vortex800/dash/alerts/ThresholdAlertManager.kt")
main_activity = read("app/src/main/java/com/vortex800/dash/MainActivity.kt")
manifest = read("app/src/main/AndroidManifest.xml")

a = app_gradle
check("release version is 1.0.0 / versionCode 4", 'versionName = "1.0.0"' in a and "versionCode = 4" in a)
check("namespace and applicationId stay com.vortex800.dash", 'namespace = "com.vortex800.dash"' in a and 'applicationId = "com.vortex800.dash"' in a)
check("core-ktx/FileProvider dependency is explicit", "androidx-core-ktx" in read("gradle/libs.versions.toml") and "libs.androidx.core.ktx" in a)

# Mode 22 data identifier definitions and formulas.
for name, did in (("TRANS_FLUID_TEMP", "0x1940, 0x11BD"), ("ENGINE_OIL_PRESSURE", "0x115C"), ("KNOCK_RETARD", "0x11A6"), ("TOTAL_MISFIRES", "0x1206, 0x11EA")):
    line = next((ln for ln in widget_model.splitlines() if ln.strip().startswith(name + "(")), "")
    check(f"{name} Mode 22 DIDs are declared", "listOf(" + did + ")" in line)
check("custom Mode22GmPidCommand extends ObdCommand and emits mode 22", "class Mode22GmPidCommand" in mode22 and "ObdCommand()" in mode22 and 'override val mode: String = "22"' in mode22)
check("transmission temperature conversion is implemented", "((firstByte - 40.0) * 1.8) + 32.0" in mode22)
check("oil-pressure scale factor is implemented", "firstByte * 0.578" in mode22)
check("VPW knock-retard formula and alternate fallback scale are implemented", "(22.5 * firstByte) / 256.0" in mode22 and "firstByte / 16.0" in mode22)
check("misfire unsigned byte/word parsing is implemented", "payload.substring(0, 4).toIntOrNull(16)?.toDouble()" in mode22 and "firstByte.toDouble()" in mode22)
check("Mode 22 negative responses / malformed payload can be rejected while payload-only misfire bytes are supported", "compact.contains(\"7F22\")" in mode22 and "if (compact.length !in expectedLengths" in mode22 and "payload.length < 2" in mode22)
check("repository routes enhanced sensors through ordered per-PID DID candidates", "val candidateDids = GmMode22Dids.candidatesFor(pid)" in repository and "for (did in candidateDids)" in repository and "Mode22GmPidCommand(pid, did)" in repository)
check("Mode 22 commands use the same 50 ms serialized queue", "executeCommand { connection ->" in repository and "MIN_INTER_COMMAND_DELAY_MS = 50L" in repository)
check("active-PID polling rechecks widgets before transmission", "mutableActiveWidgets.value.none { it.pidType == pid }" in repository)
check("strict four-step SAE J1850 VPW handshake remains unchanged", all(x in repository for x in ("ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)")))
check("simulator provides ranges for all four new sensors", all(x in manager for x in ("PidType.TRANS_FLUID_TEMP ->", "PidType.ENGINE_OIL_PRESSURE ->", "PidType.KNOCK_RETARD ->", "PidType.TOTAL_MISFIRES ->")))

# CSV logger and Android export/share flow.
check("CSV logger uses in-memory row buffers and no DataStore", "private val rows = mutableListOf<TripCsvRow>()" in logger and "import androidx.datastore" not in logger and "preferencesDataStore" not in logger)
check("CSV output contains ISO timestamp, elapsed time and PID columns", all(x in logger for x in ("ISO_Timestamp", "Elapsed_Sec", "DateTimeFormatter.ISO_INSTANT", "columns.map(PidType::name)")))
check("filename follows Vortex800_Log timestamp naming", '"Vortex800_Log_$filenameTimestamp.csv"' in logger)
check("invalid or missing sensor readings become empty cells", "reading.status == SensorStatus.VALID" in logger and "row.values[pid].orEmpty()" in logger)
check("dashboard offers REC/STOP and 2 Hz simulation logging", '"■ STOP" else "● REC"' in app_ui and "delay(500L)" in app_ui and "telemetrySnapshots.collect" in app_ui)
check("Save CSV uses Android CreateDocument picker", 'CreateDocument("text/csv")' in app_ui and "tripCsvSaveLauncher.launch(document.fileName)" in app_ui)
check("Share CSV uses ACTION_SEND with FileProvider URI", "Intent.ACTION_SEND" in app_ui and "FileProvider.getUriForFile" in app_ui and "Intent.EXTRA_STREAM" in app_ui)
check("manifest declares restricted cache FileProvider paths", "${applicationId}.fileprovider" in manifest and "@xml/file_paths" in manifest and "android:exported=\"false\"" in manifest)

# Threshold alerts.
check("native TextToSpeech and ToneGenerator fallback exist", "TextToSpeech(appContext)" in alerts and "ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)" in alerts)
check("threshold alerts require widget opt-in and Drive Mode", "it.flashRedAboveThreshold && it.warningThreshold != null" in alerts and "if (!driveMode || muted || isClosed) return" in alerts)
check("30-second cooldown is tracked per PID", "ALERT_COOLDOWN_MS = 30_000L" in alerts and "lastAlertAtElapsedMs[pid]" in alerts)
check("speaker mute toggle is in dashboard toolbar", '"🔇" else "🔊"' in app_ui and "thresholdAlertManager.setMuted(voiceAlertsMuted)" in app_ui)
check("onDestroy closes ThresholdAlertManager and TTS resources", "thresholdAlertManager.close()" in main_activity and "textToSpeech?.shutdown()" in alerts)

# Tests and parse checks.
check("Mode 22 decoder unit tests are present", (ROOT / "app/src/test/java/com/vortex800/dash/Mode22GmPidDecoderTest.kt").exists())
check("CSV formatter/logger unit tests are present", (ROOT / "app/src/test/java/com/vortex800/dash/logging/TripCsvFormatterTest.kt").exists())
try:
    for rel in ("app/src/main/AndroidManifest.xml", "app/src/main/res/xml/file_paths.xml", "app/src/main/res/values/styles.xml", "app/src/main/res/values/strings.xml"):
        ET.parse(ROOT / rel)
    xml_ok = True
except ET.ParseError:
    xml_ok = False
check("manifest and all relevant resource XML parse", xml_ok)
try:
    tomllib.loads(read("gradle/libs.versions.toml"))
    toml_ok = True
except tomllib.TOMLDecodeError:
    toml_ok = False
check("Gradle version catalog parses as TOML", toml_ok)

kt_files = list((ROOT / "app/src/main/java").rglob("*.kt")) + list((ROOT / "app/src/test/java").rglob("*.kt"))
wrong_packages = []
for path in kt_files:
    base = ROOT / ("app/src/test/java" if "src/test/java" in str(path) else "app/src/main/java")
    expected = ".".join(path.relative_to(base).with_suffix("").parts[:-1])
    match = re.search(r"^package\s+([\w.]+)", path.read_text(encoding="utf-8"), re.MULTILINE)
    if not match or match.group(1) != expected:
        wrong_packages.append(str(path.relative_to(ROOT)))
check("all Kotlin packages remain aligned with source paths", not wrong_packages)

failed = [name for name, ok in checks if not ok]
for name, ok in checks:
    print(f"{'PASS' if ok else 'FAIL'}: {name}")
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
if failed:
    sys.exit(1)
