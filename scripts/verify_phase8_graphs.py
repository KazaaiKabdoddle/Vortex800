#!/usr/bin/env python3
"""Static regression guards for Phase 8 live telemetry graphs."""
from pathlib import Path
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text()
SCREEN_PATH = ROOT / "app/src/main/java/com/vortex800/dash/ui/GraphsScreen.kt"
VM_PATH = ROOT / "app/src/main/java/com/vortex800/dash/ui/TelemetryGraphViewModel.kt"
HISTORY_PATH = ROOT / "app/src/main/java/com/vortex800/dash/ui/TelemetryGraphHistory.kt"
SCREEN = SCREEN_PATH.read_text()
VM = VM_PATH.read_text()
HISTORY = HISTORY_PATH.read_text()
BUILD = (ROOT / "app/build.gradle.kts").read_text()
CATALOG = tomllib.loads((ROOT / "gradle/libs.versions.toml").read_text())

checks = []
def check(name, condition):
    checks.append((name, bool(condition)))

# Navigation and screen routing.
check("Graphs is a fourth bottom-navigation destination", 'GRAPHS("Graphs", "GRAPHS", "Graphs")' in APP)
check("Graphs tab uses auto-mirrored rounded ShowChart icon", "Icons.AutoMirrored.Rounded.ShowChart" in APP and "androidx.compose.material.icons.automirrored.rounded.ShowChart" in APP)
check("all five destinations are enumerated by bottom navigation", "MainDestination.values().forEach" in APP and all(x in APP for x in ("DASHBOARD", "CONNECTION", "DIAGNOSTICS", "GRAPHS", "TERMINAL")))
check("short bottom labels do not wrap", "page.navLabel, maxLines = 1, softWrap = false" in APP)
check("landscape bottom navigation has added vertical room and weighted sizing for five items", ".height(72.dp)" in APP and "modifier = Modifier.weight(1f)" in APP)
check("Graphs destination routes to the dedicated screen", "MainDestination.GRAPHS -> GraphsScreen(" in APP)

# New screen reads existing repository sensor StateFlows.
check("graphs screen obtains ViewModel from lifecycle ViewModel store", "viewModel<TelemetryGraphViewModel>" in SCREEN or ": TelemetryGraphViewModel = viewModel(" in SCREEN)
check("ViewModel collects repository StateFlows", "repository::sensorFlow" in VM and "combine(pids.map(repository::sensorFlow))" in VM)
check("Graphs screen does not define its own OBD transport or command", not any(x in SCREEN + VM for x in ("Socket(", "ObdCommand(", "connectWifi(", "connectBluetooth(")))
check("Graphs uses existing active-widget selection to activate chart PIDs", "MainDestination.GRAPHS -> graphSelectedPids.map { pid -> DashboardWidget(pidType = pid) }" in APP and "repository.setActiveWidgets(visiblePids)" in APP)
check("chart sensor selection is capped at four", "MAX_SELECTED_SENSORS = 4" in VM and "selectedPids.size < TelemetryGraphViewModel.MAX_SELECTED_SENSORS" in SCREEN)
check("last selected sensor cannot be removed", "changed.isNotEmpty()" in SCREEN)

# Required sensor selector.
for label in ("RPM", "Speed", "Coolant Temp", "Voltage", "STFT B1", "LTFT B1", "STFT B2", "LTFT B2", "O2 B1S1", "O2 B2S1", "MAF", "Throttle", "Knock Retard", "Misfires"):
    check(f"sensor selector includes {label}", f'"{label}"' in SCREEN)
check("sensor selector uses horizontally scrolling filter chips", "horizontalScroll(rememberScrollState())" in SCREEN and "FilterChip(" in SCREEN)

# Graph displays and controls.
check("stacked mode is default", "MutableStateFlow(GraphDisplayMode.STACKED)" in VM)
check("stacked charts use independent Canvas line plots", "Canvas(" in SCREEN and "StackedSensorGraphCard(" in SCREEN)
check("stacked chart includes Min/Avg/Max", all(x in SCREEN for x in ('GraphStat(pid, "MIN"', 'GraphStat(pid, "AVG"', 'GraphStat(pid, "MAX"')))
check("stacked chart calculates per-channel axis auto range", "chartRange(minimum, maximum)" in SCREEN)
check("overlay mode normalizes each series to 0–100", "normalizeTelemetryGraphValue" in SCREEN and "NORMALIZED COMPARISON" in SCREEN)
check("overlay chart includes per-channel colored legend", "series.forEach { (pid, color, channel)" in SCREEN and "background(color, CircleShape)" in SCREEN)
check("time windows include 30s 60s 3m and 5m", all(x in VM for x in ('"30s"', '"60s"', '"3m"', '"5m"')))
check("history retention is capped at five minutes", "MAX_RETENTION_MILLIS: Long = 5 * 60 * 1000L" in HISTORY)
check("history also has a bounded point-count cap", "MAX_POINTS: Int = 6_000" in HISTORY)
check("pause/live toggle is present", 'if (paused) "▶  Live" else "Ⅱ  Pause"' in SCREEN and "fun setPaused(paused: Boolean)" in VM)
check("paused graph exposes a scrub slider", "SCRUB HISTORY" in SCREEN and "Slider(value = scrubFraction" in SCREEN)
check("Clear History control clears buffer without republishing cached values", "graphViewModel.clearHistory()" in SCREEN and "acceptOnlyAfterEpochMillis = nowEpochMillis" in HISTORY)
check("duplicate sensor timestamps are not recorded repeatedly", "sampleTimestamp <= previousTimestamp" in HISTORY)
check("non-valid, missing and non-finite data are excluded", all(x in HISTORY for x in ("SensorStatus.VALID", "ReadingSource.NONE", "!value.isFinite()")))
check("display units use existing speed and temperature converters", "DisplayUnitConverter.speedFromKmh" in SCREEN and "DisplayUnitConverter.temperatureFromCelsius" in SCREEN)
check("existing per-widget display preferences are reused", "DisplayUnitPreferenceStore" in SCREEN and "unitStore::speedUnit" in SCREEN and "unitStore::temperatureUnit" in SCREEN)
check("graph UI reads active Material theme colors", "MaterialTheme.colorScheme.primary" in SCREEN and "MaterialTheme.colorScheme.surface" in SCREEN and "MaterialTheme.colorScheme.onSurface" in SCREEN)

# Dependency declarations for the requested icon and lifecycle ViewModel.
check("lifecycle ViewModel Compose dependency is declared", "androidx-lifecycle-viewmodel-compose" in (ROOT / "gradle/libs.versions.toml").read_text() and "libs.androidx.lifecycle.viewmodel.compose" in BUILD)
check("ViewModel factory supports Lifecycle CreationExtras API", "androidx.lifecycle.viewmodel.CreationExtras" in VM and "create(modelClass: Class<T>, extras: CreationExtras)" in VM)
check("rounded Material chart icon dependency is declared", "compose-material-icons-extended" in (ROOT / "gradle/libs.versions.toml").read_text() and "libs.compose.material.icons.extended" in BUILD)
check("version catalog parses as TOML", isinstance(CATALOG, dict))

failed = [name for name, passed in checks if not passed]
for name, passed in checks:
    print(("PASS" if passed else "FAIL") + ": " + name)
print(f"\n{len(checks) - len(failed)}/{len(checks)} Phase 8 static checks passed")
if failed:
    raise SystemExit(1)
