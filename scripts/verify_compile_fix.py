#!/usr/bin/env python3
"""Static checks for the Vortex800 compileSdk / Compose smart-cast fixes.

Run from the project root: python scripts/verify_compile_fix.py
These checks do not replace :app:assembleDebug in Android Studio.
"""
from pathlib import Path
import re
import sys
import tomllib

ROOT = Path(__file__).resolve().parents[1]
app_gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
gauges = (ROOT / "app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt").read_text(encoding="utf-8")
libs = tomllib.loads((ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8"))

checks: list[tuple[str, bool]] = []
def check(name: str, ok: bool) -> None:
    checks.append((name, bool(ok)))

check("compileSdk is 37", re.search(r"\bcompileSdk\s*=\s*37\b", app_gradle) is not None)
check("targetSdk remains 36", re.search(r"\btargetSdk\s*=\s*36\b", app_gradle) is not None)
check("applicationId remains Vortex800", 'applicationId = "com.vortex800.dash"' in app_gradle)
check("release version remains 1.1.0 / code 5", 'versionName = "1.1.0"' in app_gradle and "versionCode = 5" in app_gradle)
check("AGP built-in Kotlin migration remains configured", "kotlin-android" not in str(libs.get("plugins", {})) and "org.jetbrains.kotlin.android" not in app_gradle)
check("Compose compiler plugin remains applied", "alias(libs.plugins.kotlin.compose)" in app_gradle)
check("Serialization plugin remains applied", "alias(libs.plugins.kotlin.serialization)" in app_gradle)
check("Java 17 compile options remain", "sourceCompatibility = JavaVersion.VERSION_17" in app_gradle and "targetCompatibility = JavaVersion.VERSION_17" in app_gradle)
check("delegated reading is captured to immutable local", "val currentValue = reading.value" in gauges)
check("threshold alert compares the local value against configured low/high bounds", "widget.thresholdBreachDirection(currentValue) != null" in gauges)
check("alert still requires valid sensor status", "reading.status == SensorStatus.VALID" in gauges)
check("no direct delegated-property smart-cast expression remains", "reading.value != null && reading.value > widget.warningThreshold" not in gauges)

failed = [name for name, ok in checks if not ok]
for name, ok in checks:
    print(f"{'PASS' if ok else 'FAIL'}: {name}")
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
sys.exit(1 if failed else 0)
