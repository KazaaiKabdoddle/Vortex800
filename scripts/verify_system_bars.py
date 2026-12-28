#!/usr/bin/env python3
"""Static checks for Vortex800's modern edge-to-edge system-bar handling.

Run from the project root with: python scripts/verify_system_bars.py
These checks do not replace an Android Gradle build or on-device UI validation.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
main = (ROOT / "app/src/main/java/com/vortex800/dash/MainActivity.kt").read_text(encoding="utf-8")
app = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text(encoding="utf-8")
repository = (ROOT / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt").read_text(encoding="utf-8")
versions = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")

checks: list[tuple[str, bool]] = [
    ("AndroidX Core KTX 1.17.0 or newer is declared", 'coreKtx = "1.17.0"' in versions or 'coreKtx = "1.18.0"' in versions),
    ("MainActivity enables edge-to-edge through WindowCompat", "WindowCompat.enableEdgeToEdge(window)" in main),
    ("MainActivity imports WindowCompat", "import androidx.core.view.WindowCompat" in main),
    ("Compose uses WindowInsetsControllerCompat", "import androidx.core.view.WindowInsetsControllerCompat" in app and "WindowInsetsControllerCompat(it, it.decorView)" in app),
    ("daylight theme keeps dark status-bar icons", "isAppearanceLightStatusBars = useDarkSystemBarIcons" in app),
    ("daylight theme keeps dark navigation-bar icons", "isAppearanceLightNavigationBars = useDarkSystemBarIcons" in app),
    ("prior system-bar icon state is restored", "isAppearanceLightStatusBars = oldLightStatusBars" in app and "isAppearanceLightNavigationBars = oldLightNavigationBars" in app),
    ("Drive Mode screen-awake flag remains implemented", "FLAG_KEEP_SCREEN_ON" in app),
    ("deprecated system-bar properties and flags are absent from app Kotlin source", not any(token in main + app for token in (".statusBarColor", ".navigationBarColor", ".systemUiVisibility", "SYSTEM_UI_FLAG_LIGHT_STATUS_BAR", "SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR"))),
    ("SAE J1850 VPW repository implementation remains present", "initializeVpWInRequiredOrder" in repository and "SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)" in repository),
]

for name, passed in checks:
    print(f"{'PASS' if passed else 'FAIL'}: {name}")

print(f"\n{sum(ok for _, ok in checks)}/{len(checks)} system-bar checks passed")
sys.exit(0 if all(ok for _, ok in checks) else 1)
