## Summary
<!-- Briefly describe what this Pull Request changes and why -->

## Type of Change
- [ ] Bug fix (non-breaking change that resolves an issue)
- [ ] New feature / UI enhancement (dashboard, graphs, theme, or logger)
- [ ] New verified Mode 01 or GM Mode 22 PID
- [ ] Documentation or build/dependency update

## Hardware & Protocol Verification
- **Test Vehicle / Controller:** *(e.g., 2000 Chevrolet Silverado 1500 · 5.3L LM7 · GM P01 PCM, Bench PCM, or Simulator Mode)*
- **OBD-II Adapter & Transport:** *(e.g., OBDLink LX Bluetooth SPP, vLinker Wi-Fi TCP)*
- **Protocol Verified:** SAE J1850 VPW / GM Class 2 (`ATSP2`)

## Checklist
- [ ] Preserves the `ATZ -> ATE0 -> ATL0 -> ATSP2` initialization sequence and 50 ms command cooldown
- [ ] Uses physical header framing (`ATSH 6C 10 F1`) and restores `ATSH 68 6A F1` for any GM Mode 22 queries
- [ ] Missing or unsupported responses remain **`No data`** (no fabricated `0` values)
- [ ] Unit tests (`./gradlew test`) pass with zero new compiler warnings
