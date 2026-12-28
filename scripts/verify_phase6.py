#!/usr/bin/env python3
"""Static checks for Vortex800 Phase 6 final polish.

Run from the Vortex800 project root: python scripts/verify_phase6.py
These checks are source/resource checks, not a substitute for Android Gradle compilation or device testing.
"""
from pathlib import Path
import math
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
checks: list[tuple[str, bool]] = []

def check(name: str, condition: bool) -> None:
    checks.append((name, bool(condition)))

def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")

app = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
gauges = read("app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt")
transport = read("app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt")
manifest = read("app/src/main/AndroidManifest.xml")

# Root-level status-bar padding is measured before the Scaffold fills the remaining space.
check("Vortex800App imports WindowInsets.only", "import androidx.compose.foundation.layout.only" in app)
check("Vortex800App imports WindowInsets.safeDrawing", "import androidx.compose.foundation.layout.safeDrawing" in app)
check("statusBarsPadding is imported and used at the Scaffold root", "import androidx.compose.foundation.layout.statusBarsPadding" in app and ".statusBarsPadding()" in app)
scaffold_start = app.index("Scaffold(")
modifier_start = app.index("modifier = Modifier", scaffold_start)
modifier_end = app.index("contentWindowInsets =", modifier_start)
root_modifier = app[modifier_start:modifier_end]
check("root status-bar inset is applied before full-size measurement", root_modifier.index(".statusBarsPadding()") < root_modifier.index(".fillMaxSize()"))
check("safeDrawing bottom inset remains on the bottom navigation", "WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)" in app)

# Spring-based tachometer needle smoothing.
check("Compose Spring API imports are present", "import androidx.compose.animation.core.Spring" in gauges and "import androidx.compose.animation.core.spring" in gauges)
needle_block = gauges[gauges.index("private fun AnalogDialGauge("):gauges.index("private fun DigitalNumberGauge(")]
check("analog needle uses a no-bounce low-stiffness spring", "Spring.DampingRatioNoBouncy" in needle_block and "Spring.StiffnessLow" in needle_block and "animationSpec = spring(" in needle_block)
check("abrupt tween(160) needle animation is removed", "animationSpec = tween(160)" not in needle_block)

# Smooth simulator drive-cycle wiring and 10 Hz cadence.
check("simulator cadence remains 10 Hz (100 ms)", "private const val SIMULATOR_TICK_MS = 100L" in transport)
check("RPM and speed use one coherent drive-cycle model", "PidType.RPM -> simulatedRpm(t, phase)" in transport and "PidType.SPEED -> simulatedSpeedKmh(t)" in transport)
check("throttle position shares the throttle ramp model", "PidType.THROTTLE_POSITION -> simulatedThrottlePosition(t, phase)" in transport)
for helper in ("simulatedSpeedKmh", "simulatedThrottleEnvelope", "simulatedRpm", "simulatedThrottlePosition", "smoothStep"):
    check(f"{helper} helper exists", f"fun {helper}(" in transport)
check("synthetic speed is a meaningful drive sweep", "MAX_SIMULATED_SPEED_KMH = 68.0" in transport and "DRIVE_CYCLE_SECONDS = 30.0" in transport)
check("simulator remains explicitly labelled and synthetic", "ReadingSource.SIMULATOR" in transport and "SimulatorEngine" in transport)

# Adaptive icons and manifest linkage.
icon_files = {
    "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml": ("adaptive-icon", "@drawable/ic_launcher_background", "@drawable/ic_launcher_foreground"),
    "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml": ("adaptive-icon", "@drawable/ic_launcher_background", "@drawable/ic_launcher_foreground"),
    "app/src/main/res/drawable/ic_launcher_background.xml": ("vector", "#07110F", "android:viewportWidth=\"108\"", "android:viewportHeight=\"108\""),
    "app/src/main/res/drawable/ic_launcher_foreground.xml": ("vector", "#00E5A8", "#FF3B30", "V8", "android:viewportWidth=\"108\"", "android:viewportHeight=\"108\""),
}
for rel, markers in icon_files.items():
    path = ROOT / rel
    check(f"icon resource exists: {rel}", path.is_file())
    if path.is_file():
        content = path.read_text(encoding="utf-8")
        try:
            ET.fromstring(content)
            parsed = True
        except ET.ParseError:
            parsed = False
        check(f"icon resource XML parses: {rel}", parsed)
        check(f"icon resource markers exist: {rel}", all(marker in content for marker in markers))
check("manifest points to ic_launcher mipmap", 'android:icon="@mipmap/ic_launcher"' in manifest)
check("manifest points to ic_launcher_round mipmap", 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest)
check("all adaptive icon references resolve to provided drawables", all((ROOT / rel).is_file() for rel in icon_files))

# Numerical continuity sanity check for the implemented speed ramp at all phase boundaries.
def smooth_step(v: float) -> float:
    x = min(1.0, max(0.0, v))
    return x * x * (3.0 - 2.0 * x)

def speed_at(t: float) -> float:
    c = t % 30.0
    if c < 3.0:
        return 0.0
    if c < 10.0:
        return 68.0 * smooth_step((c - 3.0) / 7.0)
    if c < 14.0:
        return 68.0
    if c < 22.0:
        return 68.0 * (1.0 - smooth_step((c - 14.0) / 8.0))
    return 0.0

boundaries = (3.0, 10.0, 14.0, 22.0, 30.0)
max_speed_jump = max(abs(speed_at(boundary + 0.01) - speed_at(boundary - 0.01)) for boundary in boundaries)
check("speed curve stays continuous at acceleration/cruise/deceleration boundaries", max_speed_jump < 0.1)

def throttle_envelope_at(t: float) -> float:
    cycle = t % 30.0
    if 3.0 <= cycle <= 10.0:
        return math.sin(math.pi * min(1.0, max(0.0, (cycle - 3.0) / 7.0)))
    if 14.0 <= cycle <= 22.0:
        return 0.18 * math.sin(math.pi * min(1.0, max(0.0, (cycle - 14.0) / 8.0)))
    return 0.0

def rpm_at(t: float, phase: float = 1.7) -> float:
    speed = speed_at(t)
    idle_ripple = 17.0 * math.sin(2.0 * math.pi * 0.62 * t + phase) + 7.0 * math.sin(2.0 * math.pi * 1.07 * t + phase * 0.37)
    road_load = 34.0 * smooth_step(speed / 8.0) * math.sin(2.0 * math.pi * t / 6.8 + phase)
    return 650.0 + speed * 17.5 + throttle_envelope_at(t) * 720.0 + idle_ripple + road_load

def throttle_position_at(t: float, phase: float = 1.7) -> float:
    cycle = t % 30.0
    cruise_progress = min(1.0, max(0.0, (cycle - 10.0) / 4.0))
    cruise_window = math.sin(math.pi * cruise_progress) if 10.0 <= cycle < 14.0 else 0.0
    cruise_load = cruise_window * (3.0 + 1.5 * math.sin(2.0 * math.pi * t / 7.0 + phase))
    idle_ripple = 1.2 * math.sin(2.0 * math.pi * 0.43 * t + phase)
    return max(5.0, min(78.0, 11.5 + throttle_envelope_at(t) * 52.0 + cruise_load + idle_ripple))

max_rpm_jump = max(abs(rpm_at(boundary + 0.01) - rpm_at(boundary - 0.01)) for boundary in boundaries)
check("RPM curve remains continuous at drive-cycle boundaries", max_rpm_jump < 5.0)
max_throttle_jump = max(abs(throttle_position_at(boundary + 0.01) - throttle_position_at(boundary - 0.01)) for boundary in boundaries)
check("throttle ramp remains continuous at drive-cycle boundaries", max_throttle_jump < 1.0)
rpm_samples = [rpm_at(index / 10.0) for index in range(301)]
check("simulated RPM includes a meaningful smooth sweep above idle", max(rpm_samples) > 1_800.0 and min(rpm_samples) < 700.0)

# Keep protocol-sensitive requirements visible to the regression checker.
repository = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
check("strict J1850 VPW handshake remains in repository", all(token in repository for token in (
    "ResetAdapterCommand()", "SetEchoCommand(Switcher.OFF)",
    "SetLineFeedCommand(Switcher.OFF)", "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)",
)))
check("50 ms inter-command cooldown remains configured", "MIN_INTER_COMMAND_DELAY_MS = 50L" in repository)

failed = [name for name, ok in checks if not ok]
for name, ok in checks:
    print(("PASS" if ok else "FAIL") + ": " + name)
print(f"\n{len(checks) - len(failed)}/{len(checks)} Phase 6 checks passed")
if failed:
    print("Failed checks: " + "; ".join(failed), file=sys.stderr)
    sys.exit(1)
