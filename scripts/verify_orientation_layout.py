#!/usr/bin/env python3
"""Static guardrails for Vortex800 orientation/landscape fixes."""
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
APP = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text(encoding="utf-8")
TERM = (ROOT / "app/src/main/java/com/vortex800/dash/ui/TerminalScreen.kt").read_text(encoding="utf-8")
MAIN = (ROOT / "app/src/main/java/com/vortex800/dash/MainActivity.kt").read_text(encoding="utf-8")
checks = {
    "selected navigation destination is saveable": "rememberSaveable { mutableStateOf(MainDestination.DASHBOARD) }" in APP,
    "landscape top bar applies horizontal safe drawing insets": "Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))" in APP,
    "landscape content container applies horizontal safe drawing insets": ".then(if (isLandscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)) else Modifier)" in APP,
    "landscape bottom navigation applies horizontal safe drawing insets": APP.count("windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))") >= 3,
    "DTC screen gets orientation flag": "isLandscape = isLandscape" in APP and "private fun DiagnosticsScreen(\n    isLandscape: Boolean," in APP,
    "DTC screen scrolls in landscape only": ".then(if (isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)" in APP,
    "DTC scroll area includes extra landscape bottom padding": "bottom = if (isLandscape) 32.dp else 16.dp" in APP,
    "terminal detects landscape configuration": "LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE" in TERM,
    "terminal screen scrolls in landscape only": ".then(if (isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)" in TERM,
    "terminal log has at least 180dp landscape minimum height": "heightIn(min = 180.dp, max = 280.dp)" in TERM,
    "quick probe sheet is constrained in landscape": "if (isLandscape) Modifier.fillMaxHeight(0.88f) else Modifier" in TERM,
    "quick probe list remains scrollable in landscape": "Modifier.weight(1f, fill = false).heightIn(max = 260.dp)" in TERM,
    "activity uses retained ViewModel": "private val activityModel: MainActivityModel by viewModels" in MAIN,
    "repository is owned by ViewModel": "val repository = ObdRepository(application.applicationContext)" in MAIN,
    "repository cleanup happens on ViewModel clear, not Activity destroy": "override fun onCleared()" in MAIN and "repository.close()" in MAIN and "override fun onDestroy()" not in MAIN,
}
failed = [name for name, passed in checks.items() if not passed]
for name, passed in checks.items():
    print(f"[{'PASS' if passed else 'FAIL'}] {name}")
print(f"\n{len(checks)-len(failed)}/{len(checks)} checks passed")
raise SystemExit(1 if failed else 0)
