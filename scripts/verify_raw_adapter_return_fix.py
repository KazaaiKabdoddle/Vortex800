#!/usr/bin/env python3
"""Regression check for executeRawAdapterCommandLocked's explicit result return."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
source_path = root / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt"
source = source_path.read_text(encoding="utf-8")
start = source.index("private suspend fun executeRawAdapterCommandLocked(")
end = source.index("/** Read a prompt-terminated ASCII ELM reply", start)
method = source[start:end]
checks = {
    "block-bodied String function explicitly returns try expression": "return try {" in method,
    "successful response is the try expression result": "            response\n        } finally {" in method,
    "command completion timestamp is preserved in finally": "lastCommandCompletedAtMs = SystemClock.elapsedRealtime().coerceAtLeast(1L)" in method,
    "blank/no-response guard remains present": "if (response.isBlank()) throw IOException(" in method,
}
failed = []
for label, passed in checks.items():
    print(f"{'PASS' if passed else 'FAIL'}: {label}")
    if not passed:
        failed.append(label)
print(f"{len(checks) - len(failed)}/{len(checks)} checks passed")
raise SystemExit(1 if failed else 0)
