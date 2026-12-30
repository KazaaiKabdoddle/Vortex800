#!/usr/bin/env python3
"""Static guardrails for Phase 11 saved CSV replay; not a substitute for Gradle/device tests."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
def read(path): return (ROOT / path).read_text(encoding="utf-8")
def check(name, condition):
    print(("PASS: " if condition else "FAIL: ") + name)
    return bool(condition)

repo = read("app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt")
engine = read("app/src/main/java/com/vortex800/dash/replay/CsvReplayEngine.kt")
reading = read("app/src/main/java/com/vortex800/dash/model/SensorReading.kt")
app = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
graphs = read("app/src/main/java/com/vortex800/dash/ui/GraphsScreen.kt")
vm = read("app/src/main/java/com/vortex800/dash/ui/TelemetryGraphViewModel.kt")
bar = read("app/src/main/java/com/vortex800/dash/ui/CsvReplayBar.kt")
tests = read("app/src/test/java/com/vortex800/dash/replay/CsvReplayParserTest.kt")
readme = read("README.md")
notes = read("docs/RELEASE_NOTES_v1.0.0.md")
checks = [
    ("REPLAY source added without removing existing sources", "enum class ReadingSource { NONE, VEHICLE, SIMULATOR, REPLAY }" in reading),
    ("Parser supports quoted CSV fields", "splitCsvRow" in engine and "quoted" in engine),
    ("Parser uses Elapsed_Sec and ISO timestamps", "elapsedsec" in engine and "isotimestamp" in engine),
    ("Parser explicitly preserves No data and blank cells", 'equals("No data", true)' in engine and "SensorStatus.NO_DATA" in engine),
    ("Parser marks valid values as REPLAY/VALID", "source = ReadingSource.REPLAY" in engine and "status = SensorStatus.VALID" in engine),
    ("All current PidType enum names can be mapped", "PidType.valueOf(name.uppercase(Locale.US))" in engine),
    ("Playback speeds are restricted to 1x/2x/5x/10x", "setOf(1, 2, 5, 10)" in repo),
    ("Playback delay follows elapsed frame deltas and speed", "after - before" in repo and "current.playbackSpeed" in repo),
    ("Replay updates the existing per-PID StateFlows", "mutableSensorReadings.getValue(pid).value = reading" in repo),
    ("Replay exposes the timeline prefix for Graphs", "session.frames.take(safeIndex + 1)" in repo and "repository.replayFrames.collect" in vm),
    ("Replay persistence restores the last file at startup", 'File(appContext.filesDir, "last-csv-replay.csv")' in repo and "restore_last_session" in repo),
    ("Replay disconnects live transport before starting", "disconnect()" in repo[repo.find("suspend fun loadCsvReplay"):repo.find("fun setReplayPlaying")]),
    ("New live connections and Simulator Mode are blocked during replay", "if (mutableReplayState.value.isReplayActive) return false" in repo and "if (mutableReplayState.value.isReplayActive) return@withContext" in repo),
    ("Exit removes persisted replay and resets readings", "replayFile.delete()" in repo and "suspend fun unloadCsvReplay" in repo),
    ("Dashboard and Graphs both expose Load CSV", app.count("Load CSV") >= 2 and "Load CSV" in graphs),
    ("Document picker requests CSV/text MIME types", '"text/*", "text/csv", "text/comma-separated-values"' in app),
    ("Shared replay bar includes stepping, speed, slider and exit", all(x in bar for x in ["onStep(-1)", "onStep(1)", 'listOf(1, 2, 5, 10)', "Slider(", "onExit"])),
    ("Graphs offers Full Log window and replay timeline", 'FULL_LOG("Full Log"' in vm and "SAVED SESSION GRAPHS" in graphs),
    ("Unit tests cover diagnostic, legacy, no-data and all enum mappings", all(x in tests for x in ["parsesDiagnosticCsvAndElapsedDeltas", "supportsLegacyPidOnlyCsvAndQuotedCells", "mapsEveryPidTypeByLegacyEnumHeader", "No data"])),
    ("README and release notes document Phase 11", "Saved Trip CSV Session Replay" in readme and "Saved Trip CSV Replay (Phase 11)" in notes),
    ("Live VPW handshake and 50 ms cooldown remain unchanged", "private suspend fun initializeVpWInRequiredOrder()" in repo and "MIN_INTER_COMMAND_DELAY_MS = 50L" in repo),
]
failed = sum(not check(name, ok) for name, ok in checks)
print(f"{len(checks)-failed}/{len(checks)} Phase 11 static checks passed.")
sys.exit(1 if failed else 0)
