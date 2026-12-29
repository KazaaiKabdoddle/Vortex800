#!/usr/bin/env python3
"""Static regression checks for the Phase 8 GraphsScreen Kotlin compile fix."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCREEN = (ROOT / "app/src/main/java/com/vortex800/dash/ui/GraphsScreen.kt").read_text()
checks: list[tuple[str, bool]] = []

def check(label: str, condition: bool) -> None:
    checks.append((label, bool(condition)))

check("speed preference passes widget ID to speedUnit", "speedWidget?.id?.let(unitStore::speedUnit)" in SCREEN)
check("temperature preference passes widget ID to temperatureUnit", "coolantWidget?.id?.let(unitStore::temperatureUnit)" in SCREEN)
check("stacked chart receives paused state", "private fun StackedSensorGraphCard(\n    pid: PidType,\n    paused: Boolean," in SCREEN and "pid = pid,\n                    paused = paused," in SCREEN)
check("overlay chart receives paused state", "private fun OverlaySensorGraphCard(\n    selectedPids: List<PidType>,\n    paused: Boolean," in SCREEN and "selectedPids = selectedPids,\n                paused = paused," in SCREEN)
check("stacked END/NOW marker uses explicit paused parameter", 'Text(if (paused) "END" else "NOW"' in SCREEN)
check("overlay END/NOW marker uses explicit paused parameter", SCREEN.count('Text(if (paused) "END" else "NOW"') == 2)

for label, passed in checks:
    print(f"{'PASS' if passed else 'FAIL'}: {label}")
failed = sum(not passed for _, passed in checks)
print(f"{len(checks)-failed}/{len(checks)} Graphs compile-fix checks passed")
raise SystemExit(1 if failed else 0)
