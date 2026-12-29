#!/usr/bin/env python3
"""Static Phase 3 source/requirements checks for Vortex800.

Run from the project root with: python scripts/verify_phase3.py
These checks do not replace an Android Gradle build or device-level verification.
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
widget_model = read("app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt")
profile_model = read("app/src/main/java/com/vortex800/dash/model/DashboardProfile.kt")
profile_collection = read("app/src/main/java/com/vortex800/dash/model/DashboardProfileCollection.kt")
profile_store = read("app/src/main/java/com/vortex800/dash/data/DashboardProfileStore.kt")
repository = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
gauges = read("app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt")
canvas = read("app/src/main/java/com/vortex800/dash/ui/DashboardScreen.kt")
editor = read("app/src/main/java/com/vortex800/dash/ui/WidgetEditorSheet.kt")
profiles = read("app/src/main/java/com/vortex800/dash/ui/ProfilesSheet.kt")
app_ui = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
colors = read("app/src/main/java/com/vortex800/dash/ui/ThemeColors.kt")

# Project identity/version.
check("project namespace is com.vortex800.dash", 'namespace = "com.vortex800.dash"' in app_gradle)
check("applicationId is com.vortex800.dash", 'applicationId = "com.vortex800.dash"' in app_gradle)
check("root Gradle project is Vortex800", 'rootProject.name = "Vortex800"' in settings)
check("Phase 4 release version is 1.0.0 / code 4", 'versionName = "1.0.0"' in app_gradle and 'versionCode = 4' in app_gradle)

# Gauge family and per-PID observation.
for composable in ("AnalogDialGauge", "DigitalNumberGauge", "ProgressBarGauge", "SparklineGauge"):
    check(f"{composable} gauge implementation exists", f"fun {composable}(" in gauges)
check("analog dial uses Canvas arc, ticks, and needle", "drawArc(track" in gauges and "majorTicks" in gauges and "needleAngle" in gauges)
check("digital gauge tracks session min/max", "sessionMin" in gauges and "sessionMax" in gauges)
check("progress bar supports horizontal and vertical segmented layouts", "val isVertical" in gauges and "val segments = 12" in gauges and "val segments = 16" in gauges)
check("sparkline stores the last 60 samples", "remember(widget.id, widget.pidType) { mutableStateListOf<Double>() }" in gauges and "while (history.size > 60)" in gauges)
check("each panel collects only its own sensor StateFlow", "readingFlow.collectAsStateWithLifecycle()" in gauges and "repository.sensorFlow(widget.pidType)" in canvas)
check("threshold alert and red flash styling exist", "flashRedAboveThreshold" in gauges and "Color(0xFFFF313B)" in gauges)

# Interactive canvas and panel editor.
check("edit canvas draws alignment grid", "if (editMode)" in canvas and "gridSizeDp" in canvas and "drawLine(gridColor" in canvas)
check("drag handle uses detectDragGestures", "detectDragGestures(" in canvas and "⠿ MOVE" in canvas)
check("resize handle uses detectDragGestures and width/height updates", "snappedWidth" in canvas and "snappedHeight" in canvas and "widthDp =" in canvas and "heightDp =" in canvas)
check("snap-to-grid toggle is wired to profile", ("Snap ON" in app_ui or "Snap: ON" in app_ui) and "snapToGrid = !it.snapToGrid" in app_ui)
check("Add Panel lets user select any PidType", "PidType.values().forEach" in app_ui and "showAddPanelDialog" in app_ui)
check("panel editor uses ModalBottomSheet", "ModalBottomSheet" in editor)
check("panel editor selects PidType and GaugeStyle", "EnumPicker(\"Sensor / PID\"" in editor and "EnumPicker(\"Gauge style\"" in editor)
check("panel editor supports low/high thresholds, flash, global theme and delete", "warningThreshold = thresholdText.toDoubleOrNull()" in editor and "lowWarningThreshold = lowThresholdText.toDoubleOrNull()" in editor and "flashRedAboveThreshold = flashRed" in editor and "useGlobalTheme = useGlobal" in editor and "Delete Panel" in editor)
check("hex/HSV picker has H/S/V sliders and hex text field", "ColorHexEditor" in editor and "Slider(value = hue" in editor and "Slider(value = saturation" in editor and "Slider(value = brightness" in editor)

# Themes, profiles, persistence and JSON.
theme_names = ["SILVERADO_VFD_TEAL_GREEN", "AMBER_NIGHT", "MIDNIGHT_CARBON", "DAYLIGHT_HIGH_CONTRAST", "CUSTOM"]
check("all five requested theme presets exist", all(name in profile_model for name in theme_names) and '"#00E5A8"' in profile_model)
check("profile collection stores profiles and active profile ID", "activeProfileId: String" in profile_collection and "profiles: List<DashboardProfile>" in profile_collection)
check("DataStore Preferences persistence is implemented", "preferencesDataStore" in profile_store and "store.edit" in profile_store and "profiles_json" in profile_store)
check("profiles sheet can switch and create saved layouts", "onSelectProfile" in profiles and "onCreateProfile" in profiles and "Save copy" in profiles)
check("JSON export/import launches Android document pickers", "CreateDocument(\"application/json\")" in app_ui and "OpenDocument()" in app_ui and "DashboardProfileJson.encode" in app_ui and "DashboardProfileJson.decode" in app_ui)
check("custom theme dynamically changes Material color scheme", "VortexTheme(activeProfile)" in app_ui and "lightColorScheme" in colors and "darkColorScheme" in colors)

# Navigation, keep-screen-awake, connection and DTC preservation.
check("navigation includes Dashboard, Connection, and DTC Diagnostics", all(name in app_ui for name in ("DASHBOARD", "CONNECTION", "DIAGNOSTICS")) and "NavigationBarItem" in app_ui)
check("Drive Mode sets FLAG_KEEP_SCREEN_ON", "FLAG_KEEP_SCREEN_ON" in app_ui and "KeepScreenAwake(enabled = destination == MainDestination.DASHBOARD && !editMode" in app_ui)
check("active PID list updates without responding to geometry-only edits", "activePidSignature = activeProfile.widgets.map { it.id to it.pidType }" in app_ui and "LaunchedEffect(destination, activePidSignature, graphSelectedPids)" in app_ui)
check("DTC screen has explicit clear confirmation", "Clear diagnostic trouble codes?" in app_ui and "repository.clearTroubleCodes()" in app_ui and "repository.readDtcResults()" in app_ui)
check("Simulator readings are clearly labeled as synthetic and DTCs are gated", "SYNTHETIC VALUES — NOT PCM DATA" in app_ui and "enabled = realConnection" in app_ui and "if (isSimulator)" in app_ui)
check("Phase 2 VPW command order is unchanged", all(command in repository for command in ("ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)", "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)")) and "MIN_INTER_COMMAND_DELAY_MS = 50L" in repository)

# Build metadata/source tree.
check("Compose foundation and animation are declared directly", "compose-foundation" in read("gradle/libs.versions.toml") and "compose-animation" in read("gradle/libs.versions.toml") and "libs.compose.foundation" in app_gradle and "libs.compose.animation" in app_gradle)
kt_files = list((ROOT / "app/src/main/java").rglob("*.kt")) + list((ROOT / "app/src/test/java").rglob("*.kt"))
wrong_paths = []
for path in kt_files:
    base = ROOT / ("app/src/test/java" if "src/test/java" in str(path) else "app/src/main/java")
    expected = ".".join(path.relative_to(base).with_suffix("").parts[:-1])
    match = re.search(r"^package\s+([\w.]+)", path.read_text(encoding="utf-8"), re.MULTILINE)
    if not match or match.group(1) != expected:
        wrong_paths.append(str(path.relative_to(ROOT)))
check("all Kotlin source and tests still match com.vortex800.dash paths", not wrong_paths)
check("profile collection unit tests are present", (ROOT / "app/src/test/java/com/vortex800/dash/model/DashboardProfileCollectionTest.kt").exists())

try:
    for path in ("app/src/main/AndroidManifest.xml", "app/src/main/res/values/styles.xml", "app/src/main/res/values/strings.xml"):
        ET.parse(ROOT / path)
    xml_ok = True
except ET.ParseError:
    xml_ok = False
check("manifest/resource XML parses", xml_ok)
try:
    tomllib.loads(read("gradle/libs.versions.toml"))
    toml_ok = True
except tomllib.TOMLDecodeError:
    toml_ok = False
check("Gradle version catalog parses as TOML", toml_ok)

failed = [name for name, ok in checks if not ok]
for name, ok in checks:
    print(f"{'PASS' if ok else 'FAIL'}: {name}")
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
if failed:
    sys.exit(1)
