#!/usr/bin/env python3
"""Static checks for the Vortex800 top-inset and GitHub icon carry-forward fix.

Run from the Vortex800 project root with: python scripts/verify_header_icon_fix.py
These checks do not replace Android Gradle compilation or device/launcher testing.
"""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
checks: list[tuple[str, bool]] = []

def check(name: str, ok: bool) -> None:
    checks.append((name, bool(ok)))

def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")

app = read("app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt")
activity = read("app/src/main/java/com/vortex800/dash/MainActivity.kt")
styles = read("app/src/main/res/values/styles.xml")
manifest = read("app/src/main/AndroidManifest.xml")
foreground_path = ROOT / "app/src/main/res/drawable/ic_launcher_foreground.xml"
background_path = ROOT / "app/src/main/res/drawable/ic_launcher_background.xml"
foreground = foreground_path.read_text(encoding="utf-8")
background = background_path.read_text(encoding="utf-8")

# Root inset order / header breathing room.
check("root Scaffold applies statusBarsPadding before fillMaxSize", ".statusBarsPadding()" in app and app.index(".statusBarsPadding()") < app.index(".fillMaxSize()", app.index("modifier = Modifier", app.index("Scaffold("))))
check("root screen draws themed background before conditional status-bar inset", ".background(MaterialTheme.colorScheme.background)\n                .then(if (fullScreenHud) Modifier else Modifier.statusBarsPadding())" in app or ".background(MaterialTheme.colorScheme.background)\n                .statusBarsPadding()" in app)
check("portrait header has at least 8 dp internal top breathing room", "Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)" in app)
check("landscape header has at least 8 dp vertical breathing room", ".padding(horizontal = 10.dp, vertical = 8.dp)" in app)
check("duplicate header-local top insets removed", "windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))" not in app)
check("placeholder profile/test subheader removed from header", "Text(activeProfile.name" not in app and not re.search(r'Text\("test"', app, re.IGNORECASE))

# Activity and theme safeguards.
check("MainActivity keeps edge-to-edge enabled", "WindowCompat.enableEdgeToEdge(window)" in activity)
check("theme explicitly disables fullscreen mode", '<item name="android:windowFullscreen">false</item>' in styles)
check("theme has no fitsSystemWindows attribute", "fitsSystemWindows" not in styles)
check("manifest has no fullscreen/fitsSystemWindows override", "windowFullscreen" not in manifest and "fitsSystemWindows" not in manifest)

# Adaptive icon linkage and vector geometry.
ns = {"android": "http://schemas.android.com/apk/res/android"}
for label, path, xml in (("foreground", foreground_path, foreground), ("background", background_path, background)):
    try:
        root = ET.fromstring(xml)
        parsed = True
    except ET.ParseError:
        root = None
        parsed = False
    check(f"{label} icon XML parses", parsed)
    check(f"{label} icon uses a vector drawable", root is not None and root.tag.endswith("vector"))
    if root is not None:
        check(f"{label} viewport is 108 x 108", root.attrib.get(f"{{{ns['android']}}}viewportWidth") == "108" and root.attrib.get(f"{{{ns['android']}}}viewportHeight") == "108")
        paths = root.findall("path")
        stroke_widths = [float(p.attrib[f"{{{ns['android']}}}strokeWidth"]) for p in paths if f"{{{ns['android']}}}strokeWidth" in p.attrib]
        check(f"{label} visible vector strokes are non-zero", bool(stroke_widths) and all(width > 0 for width in stroke_widths))

check("updated foreground contains high-contrast teal and redline accents", "#00E5A8" in foreground and "#FF3B30" in foreground and "#F4FFFB" in foreground)
check("background has a dark high-contrast base fill", "#07110F" in background)
check("foreground documents central 66 dp safe zone", "66dp safe zone" in foreground and "x/y 21..87" in foreground)
check("foreground gauge paths stay within intended safe zone bounds by design comment", "centered 66dp safe zone: x/y 21..87" in foreground)

for rel in ("app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml", "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml"):
    p = ROOT / rel
    check(f"adaptive icon config exists: {rel}", p.is_file())
    if p.is_file():
        text = p.read_text(encoding="utf-8")
        check(f"adaptive icon config points to refreshed drawables: {rel}", "@drawable/ic_launcher_foreground" in text and "@drawable/ic_launcher_background" in text)
check("manifest uses adaptive launcher icon and round icon", 'android:icon="@mipmap/ic_launcher"' in manifest and 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest)

failed = [name for name, ok in checks if not ok]
for name, ok in checks:
    print(f"{'PASS' if ok else 'FAIL'}: {name}")
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
if failed:
    print("Failed checks: " + "; ".join(failed), file=sys.stderr)
sys.exit(1 if failed else 0)
