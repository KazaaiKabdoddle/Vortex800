# Vortex800 — GitHub Preparation Report

## Changes in this package

- Added a root Android/Git `.gitignore` for Gradle and module build output, IDE state, `local.properties`, APK/AAB/ZIP artifacts, and local signing secrets.
- Moved all intermediate phase/fix Markdown reports and checklists out of the repository root into `docs/history/`, with an index. Root Markdown is now limited to `README.md`.
- Rewrote the root README for the current Vortex800 feature set, current Android/Gradle metadata, project structure, build/test commands, hardware verification limits, and missing-wrapper bootstrap steps.
- Updated `scripts/verify_header_insets.py` to check the current root-level `statusBarsPadding()` architecture instead of an older top-only inset layout.
- Removed seven obvious unused imports from `Vortex800App.kt`, `DashboardScreen.kt`, and `WidgetEditorSheet.kt`; no executable logic was changed by those import removals.
- Restored the approved RPM readout offset in `GaugeComponents.kt`: the incoming `Vortex800-HEADER-ICON-INSETS-FIX.zip` actually contained only generic `padding(top = 14.dp)` for all analog gauges despite its accompanying report saying the RPM readout was at `26.dp`. The current source now preserves the intended `-5.dp` RPM title and `26.dp` RPM value/unit offsets, using the previously supplied RPM-readout-fix source. No gauge physics, styles, or other layout logic was changed.
- Added `scripts/verify_repo_hygiene.py` to check required ignore rules, root-report cleanup, current README/build notes, import-use heuristics, obvious unfinished markers, unreferenced private declarations, Android XML parsing, local resource links, unreferenced app resources, adaptive-icon references, and the two RPM offsets.

## Static verification results

| Script | Result |
|---|---:|
| `verify_phase2.py` | 26/26 passed |
| `verify_phase3.py` | 40/40 passed |
| `verify_phase4.py` | 36/36 passed |
| `verify_phase6.py` | 39/39 passed |
| `verify_compile_fix.py` | 12/12 passed |
| `verify_header_icon_fix.py` | 27/27 passed |
| `verify_header_insets.py` | 7/7 passed |
| `verify_system_bars.py` | 10/10 passed |
| `verify_repo_hygiene.py` | 27/27 passed |
| **Total** | **224/224 checks passed** |

The hygiene scan examined all 25 Kotlin production/test files and all 8 Android XML files. It found zero obvious unused imports, zero obviously unreferenced private declarations, zero unreferenced app resources, zero broken local resource references, no obvious unfinished `TODO()` / `NotImplementedError` markers, and no raster launcher icon leftovers. The import/private-declaration checks are conservative static heuristics, not a proof of semantic dead-code absence.

## Important build/wrapper limitation

The incoming archive includes `gradle/wrapper/gradle-wrapper.properties` pointing to Gradle 9.5.0 but does not contain `gradlew`, `gradlew.bat`, or `gradle/wrapper/gradle-wrapper.jar`. Those standard wrapper files were not fabricated. The README documents the prerequisite command:

```bash
gradle wrapper --gradle-version 9.5.0 --distribution-type bin
```

Commit the official generated wrapper files. Then run `./gradlew assembleDebug` (or `./gradlew test`) from the project root. A full Gradle build, Android Lint, compiler type-check, APK generation, and device/PCM validation were not possible in this environment because no Gradle executable, Android SDK, or dependency cache is configured here. Static checks passing does not imply that `assembleDebug` has been executed successfully.
