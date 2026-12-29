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

# GM Mode 22 data definitions are conservative and target-P01-specific.
check("transmission temperature and oil pressure remain unverified without guesses", "TRANS_FLUID_TEMP(null" in widget_model and "ENGINE_OIL_PRESSURE(null" in widget_model and "PidType.ENGINE_OIL_PRESSURE, PidType.TRANS_FLUID_TEMP -> emptyList()" in mode22)
check("documented voltage DID 1141 uses byte / 10 conversion", "IGNITION_1_VOLTAGE = 0x1141" in mode22 and "PidType.VOLTAGE -> a / 10.0" in mode22)
check("documented knock DID 11A6 uses 22.5/256 and no unsupported fallback", "KNOCK_RETARD_VPW = 0x11A6" in mode22 and "(22.5 * a) / 256.0" in mode22 and "0x125D" not in mode22)
check("current-window total misfire DID 1200 is the sole normal-polled total", "TOTAL_MISFIRES = 0x1200" in mode22 and "PidType.TOTAL_MISFIRES -> listOf(TOTAL_MISFIRES)" in mode22)
check("cylinder mappings use the supplied P01 definition order", "0x1206, 0x1205, 0x1207, 0x1208" in mode22 and all(x in mode22 for x in ("0x11EA", "0x11EB", "0x11EC", "0x11ED")))
check("GM P01 Mode 22 uses a physical VPW header and single-response suffix", 'executeRawAdapterCommandLocked("ATSH6C10F1")' in repository and 'executeRawAdapterCommandLocked("22${didHex}01")' in repository)
check("functional VPW header is restored after enhanced request", 'executeRawAdapterCommandLocked("ATSH686AF1")' in repository and "withContext(NonCancellable)" in repository)
check("Mode 22 decoder validates exact positive service, DID, header, and byte length", 'val positiveMarker = "62$didHex"' in mode22 and 'line.substring(0, index) != "6CF110"' in mode22 and "tail.length != 2" in mode22)
check("Mode 22 decoder rejects negative, mismatched, duplicate, and unheaded payload-only data", 'line.startsWith("7F22")' in mode22 and "anyPositiveMarker != positiveMarker" in mode22 and "frames.size != 1" in mode22)
check("unsupported cylinder/pressure/temperature identifiers are never polled by routine dashboard fallback", "pollTotalMisfires" not in repository and "currentMisfireCylinderDids.forEachIndexed" in repository and "readGmMisfireDiagnostics" in repository)
check("active widget and trip-required PID status is checked before polling", "isPidRequiredForPolling(pid)" in repository and "MIN_INTER_COMMAND_DELAY_MS = 50L" in repository)
check("strict four-step SAE J1850 VPW handshake remains unchanged", all(x in repository for x in ("ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)")))
check("simulator values remain explicitly separate from real responses", "ReadingSource.SIMULATOR" in manager and "SYNTHETIC VALUES — NOT PCM DATA" in app_ui)

# CSV logger and Android export/share flow.
check("CSV logger uses in-memory row buffers and no DataStore", "private val rows = mutableListOf<TripCsvRow>()" in logger and "import androidx.datastore" not in logger and "preferencesDataStore" not in logger)
check("CSV output contains ISO timestamp, elapsed time and PID columns", all(x in logger for x in ("ISO_Timestamp", "Elapsed_Sec", "DateTimeFormatter.ISO_INSTANT", "columns.map(PidType::name)")))
check("filename follows Vortex800_Log timestamp naming", '"Vortex800_Log_$filenameTimestamp.csv"' in logger)
check("invalid or unsupported sensor readings export No data rather than a numeric value", 'else "No data"' in logger and "SensorStatus.VALID.name" in logger and "numericValue.isFinite()" in logger)
check("dashboard offers REC/STOP and 2 Hz simulation logging", '"■ STOP" else "● REC"' in app_ui and "delay(500L)" in app_ui and "telemetrySnapshots.collect" in app_ui)
check("Save CSV uses Android CreateDocument picker", 'CreateDocument("text/csv")' in app_ui and "tripCsvSaveLauncher.launch(document.fileName)" in app_ui)
check("Share CSV uses ACTION_SEND with FileProvider URI", "Intent.ACTION_SEND" in app_ui and "FileProvider.getUriForFile" in app_ui and "Intent.EXTRA_STREAM" in app_ui)
check("manifest declares restricted cache FileProvider paths", "${applicationId}.fileprovider" in manifest and "@xml/file_paths" in manifest and "android:exported=\"false\"" in manifest)

# Threshold alerts.
check("native TextToSpeech and ToneGenerator fallback exist", "TextToSpeech(appContext)" in alerts and "ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)" in alerts)
check("threshold alerts require widget opt-in and Drive Mode and evaluate low/high bounds", "filter { it.flashRedAboveThreshold }" in alerts and "widget.thresholdBreachDirection(value)" in alerts and "if (!driveMode || muted || isClosed) return" in alerts)
check("30-second cooldown is tracked per PID", "ALERT_COOLDOWN_MS = 30_000L" in alerts and "lastAlertAtElapsedMs[breach.pid]" in alerts)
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
