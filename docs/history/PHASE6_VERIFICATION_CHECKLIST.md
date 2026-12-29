# Vortex800 Phase 6 — Verification Checklist

## Automated static checks

- [x] Run `python scripts/verify_phase6.py` (Compose imports, spring needle, 10 Hz smooth simulator drive cycle, adaptive icon resources, manifest references, VPW/cooldown assertions).
- [x] Run `python scripts/verify_phase2.py` (transport, four-step J1850 VPW handshake, command cooldown, Mode 01/22 repository foundations).
- [x] Run `python scripts/verify_phase3.py` (dashboard/gauge/profile/theme regression checks).
- [x] Run `python scripts/verify_phase4.py` (Mode 22, CSV logger, and voice-alert regression checks).
- [x] Run `python scripts/verify_compile_fix.py` (AGP 9 / compileSdk 37 / Kotlin delegated-state fix checks).

## Android Studio / device checks

- [ ] Sync and run `:app:assembleDebug` with AGP 9.x, Gradle 9.5, and Android SDK Platform 37 installed.
- [ ] Verify `Vortex800App.kt` has no unresolved `safeDrawing` or `only` references.
- [ ] Enable Simulator Mode and confirm the tachometer needle glides instead of jumping.
- [ ] Observe RPM and speed over a full simulator cycle: idle, smooth acceleration, cruise, smooth deceleration, idle.
- [ ] Verify app icon and round icon in launcher previews; confirm dark carbon background, teal arc, redline, and V8 motif.
- [ ] Regression-check Bluetooth/Wi-Fi connection and actual bench PCM only after installing the build; do not interpret simulator data as real PCM data.

## Guardrails

No edits were intended to the four-command J1850 VPW handshake, serialized 50 ms command cooldown, Mode 22 command/decoder code, CSV logger, voice alert manager, dashboard coordinates, or orientation-specific layout behavior.
