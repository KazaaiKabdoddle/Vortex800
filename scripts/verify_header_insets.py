#!/usr/bin/env python3
"""Static checks for the current root-level header/system-bar inset design."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
source = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text(encoding="utf-8")
checks: list[tuple[str, bool]] = []

def check(name: str, passed: bool) -> None:
    checks.append((name, bool(passed)))
    print(f"{'PASS' if passed else 'FAIL'}: {name}")

# Root-level statusBarsPadding is intentional in the current header/insets fix.
scaffold_start = source.find("Scaffold(")
modifier_start = source.find("modifier = Modifier", scaffold_start)
fill_size = source.find(".fillMaxSize()", modifier_start)
check("root Scaffold applies statusBarsPadding before fillMaxSize", scaffold_start >= 0 and modifier_start > scaffold_start and ".statusBarsPadding()" in source[modifier_start:fill_size] and fill_size > modifier_start)
check("root draws themed background before conditional status-bar inset", ".background(MaterialTheme.colorScheme.background)\n                .then(if (fullScreenHud) Modifier else Modifier.statusBarsPadding())" in source or ".background(MaterialTheme.colorScheme.background)\n                .statusBarsPadding()" in source)
check("duplicate header-local top safeDrawing insets are absent", "windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))" not in source)
check("placeholder Text(\"test\") label is absent", not re.search(r'\bText\s*\(\s*(?:text\s*=\s*)?[\'\"]test[\'\"]', source, re.IGNORECASE))
check("portrait and landscape title headers both exist", source.count('Text("VORTEX800"') == 2)
check("portrait header uses compact but readable vertical padding", "Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)" in source)
check("landscape toolbar remains compact with vertical breathing room", ".padding(horizontal = 10.dp, vertical = 8.dp)" in source)
check("official slogan appears in both header variants", source.count("OBD-II Diagnostic Power at Your Fingertips") == 2)
check("legacy vehicle subtitle is removed", "2000 Silverado · 5.3L V8 · J1850 VPW" not in source and "5.3L · VPW" not in source)
check("Link auto-reconnect label has weighted two-line-safe row", "Auto-Reconnect on Drop" in source and "modifier = Modifier.weight(1f)" in source and "maxLines = 2" in source)

failed = [name for name, ok in checks if not ok]
print(f"\n{len(checks) - len(failed)}/{len(checks)} header-inset checks passed")
if failed:
    print("Failed checks: " + "; ".join(failed), file=sys.stderr)
    raise SystemExit(1)
