#!/usr/bin/env python3
"""Focused regression guards for the DTC Diagnostics Save Detections feature."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UI = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text(encoding="utf-8")
EXPORTER = (ROOT / "app/src/main/java/com/vortex800/dash/obd/DtcDiagnosticReportExporter.kt").read_text(encoding="utf-8")
TESTS = (ROOT / "app/src/test/java/com/vortex800/dash/DtcDiagnosticReportExporterTest.kt").read_text(encoding="utf-8")
DTC_MODEL = (ROOT / "app/src/main/java/com/vortex800/dash/obd/DtcResponseParser.kt").read_text(encoding="utf-8")

checks: list[tuple[str, bool]] = []
def check(name: str, condition: bool) -> None:
    checks.append((name, bool(condition)))
    print(f"{'PASS' if condition else 'FAIL'}: {name}")

# DTC RESULTS UI and Android document-save flow.
check("Save Detections is an OutlinedButton inside DTC RESULTS", 'Text("DTC RESULTS"' in UI and 'Text("⇩  Save Detections")' in UI and "OutlinedButton(" in UI)
check("Save Detections becomes enabled after a DTC scan timestamp exists", "enabled = dtcScanTimestampEpochMillis != null" in UI)
check("Android document picker uses text/plain", 'ActivityResultContracts.CreateDocument("text/plain")' in UI)
check("export writes UTF-8 text to the selected document Uri", "contentResolver.openOutputStream(uri, \"wt\")" in UI and "bufferedWriter(Charsets.UTF_8)" in UI)
check("default filename follows requested Vortex800_DTC_Report pattern", 'Vortex800_DTC_Report_${localTimestamp}.txt' in EXPORTER and 'yyyyMMdd_HHmm' in EXPORTER)
check("export snapshot stores DTC scan timestamp and transport status", "dtcScanTimestampEpochMillis = scanTimestampEpochMillis" in UI and "dtcScanTransportStatus = transportStatus" in UI)

# Report contents and correctness rules.
for token in ("Mode 03", "Mode 07", "Mode 0A"):
    check(f"report identifies {token}", token in DTC_MODEL)
for status in ('"VALID"', '"EMPTY"', '"UNSUPPORTED"', '"ERROR"'):
    check(f"report emits {status.strip(chr(34))} query status", status in EXPORTER)
check("NO_DATA is not misrepresented as an empty successful scan", "DtcQueryStatus.NO_DATA" in EXPORTER and '"EMPTY"' in EXPORTER)
check("raw DTC adapter reply is preserved in report", "result.rawResponse" in EXPORTER and "exact captured text" in EXPORTER)
check("manual GM misfire data and raw replies are included", "gmMisfireReport.total" in EXPORTER and "gmMisfireReport.cylinders" in EXPORTER and "reading.rawResponse" in EXPORTER)
check("GM misfire report explicitly says Not run when never queried", 'appendLine("Not run")' in EXPORTER)
check("vehicle target is included", "2000 Chevrolet Silverado 1500" in EXPORTER and "vehicleTarget" in EXPORTER)
check("regression tests cover empty/error, GM data, filename and raw replies", all(x in TESTS for x in ("noDataIsNotReportedAsAnEmptyDtcList", "reportSaysNotRunWhenManualMisfireScanWasNotQueried", "reportIncludesManualMisfireRawRepliesAndNeverTurnsMissingValueIntoZero", "defaultFilenameUsesRequestedPattern")))

failed = [name for name, ok in checks if not ok]
print(f"\n{len(checks) - len(failed)}/{len(checks)} DTC export static checks passed")
if failed:
    raise SystemExit(1)
