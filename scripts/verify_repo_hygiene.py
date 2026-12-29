#!/usr/bin/env python3
"""Static repository hygiene checks for GitHub preparation.

This is a source/resource consistency scan, not a replacement for Gradle,
Android Lint, compiler analysis, or device-level testing.
"""
from pathlib import Path
import re
import sys
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
checks: list[tuple[str, bool]] = []
failures: list[str] = []


def check(name: str, ok: bool) -> None:
    checks.append((name, bool(ok)))
    print(f"{'PASS' if ok else 'FAIL'}: {name}")
    if not ok:
        failures.append(name)


def mask_kotlin_comments_and_strings(source: str) -> str:
    """Mask Kotlin comments and string/char literals while preserving newlines."""
    out: list[str] = []
    i = 0
    state = "code"
    while i < len(source):
        if state == "code":
            if source.startswith("//", i):
                out.extend("  "); i += 2; state = "line"; continue
            if source.startswith("/*", i):
                out.extend("  "); i += 2; state = "block"; continue
            if source.startswith('"""', i):
                out.extend("   "); i += 3; state = "triple"; continue
            if source[i] == '"':
                out.append(" "); i += 1; state = "string"; continue
            if source[i] == "'":
                out.append(" "); i += 1; state = "char"; continue
            out.append(source[i]); i += 1
        elif state == "line":
            if source[i] == "\n":
                out.append("\n"); state = "code"
            else:
                out.append(" ")
            i += 1
        elif state == "block":
            if source.startswith("*/", i):
                out.extend("  "); i += 2; state = "code"
            else:
                out.append("\n" if source[i] == "\n" else " "); i += 1
        elif state == "triple":
            if source.startswith('"""', i):
                out.extend("   "); i += 3; state = "code"
            else:
                out.append("\n" if source[i] == "\n" else " "); i += 1
        else:
            char = source[i]
            if char == "\\" and i + 1 < len(source):
                out.extend("  "); i += 2
            elif (state == "string" and char == '"') or (state == "char" and char == "'"):
                out.append(" "); i += 1; state = "code"
            else:
                out.append("\n" if char == "\n" else " "); i += 1
    return "".join(out)


# Git hygiene and top-level organization.
gitignore_path = ROOT / ".gitignore"
gitignore = gitignore_path.read_text(encoding="utf-8") if gitignore_path.is_file() else ""
required_patterns = ("/build/", "**/build/", "/.gradle/", "/.idea/", "/local.properties", "*.apk", "*.aab", "*.zip")
check("root .gitignore exists", gitignore_path.is_file())
for pattern in required_patterns:
    check(f".gitignore excludes {pattern}", pattern in gitignore.splitlines())
root_markdown = sorted(p.name for p in ROOT.glob("*.md"))
check("only README.md remains as a root Markdown document", root_markdown == ["README.md"])
history_reports = list((ROOT / "docs/history").glob("*.md")) if (ROOT / "docs/history").is_dir() else []
check("historical reports/checklists are organized under docs/history", len(history_reports) >= 15 and (ROOT / "docs/history/README.md").is_file())
readme = (ROOT / "README.md").read_text(encoding="utf-8")
check("README describes current OBD, Mode 22, CSV, voice, simulator and layout features", all(token in readme for token in ("Mode 22", "CSV", "TextToSpeech", "Simulator", "Landscape", "Portrait")))
check("README documents ./gradlew assembleDebug", "./gradlew assembleDebug" in readme)
check("README discloses that Gradle wrapper launch components are absent", "does not include" in readme and "gradle-wrapper.jar" in readme)

# Version catalog parses and expected app identity/build metadata remain current.
try:
    with (ROOT / "gradle/libs.versions.toml").open("rb") as f:
        catalog = tomllib.load(f)
    catalog_ok = "versions" in catalog and "plugins" in catalog and "libraries" in catalog
except (tomllib.TOMLDecodeError, OSError):
    catalog_ok = False
check("Gradle version catalog TOML parses", catalog_ok)
app_gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
check("AGP 9 source retains compileSdk 37 and Java 17 compatibility", "compileSdk = 37" in app_gradle and "JavaVersion.VERSION_17" in app_gradle)
check("application identity and version remain Vortex800 1.0.0/code 4", 'applicationId = "com.vortex800.dash"' in app_gradle and 'versionName = "1.0.0"' in app_gradle and "versionCode = 4" in app_gradle)

# Kotlin source hygiene. Delegated getValue/setValue imports are operator-resolved.
kt_files = sorted(list((ROOT / "app/src/main/java").rglob("*.kt")) + list((ROOT / "app/src/test/java").rglob("*.kt")))
unused_imports: list[str] = []
for path in kt_files:
    original = path.read_text(encoding="utf-8")
    masked = mask_kotlin_comments_and_strings(original)
    non_import = "\n".join(line for line in masked.splitlines() if not line.lstrip().startswith("import "))
    for line in original.splitlines():
        match = re.match(r"\s*import\s+([\w.]+)(?:\s+as\s+(\w+))?\s*$", line)
        if not match:
            continue
        qualified, alias = match.groups()
        if qualified.endswith(".*"):
            continue
        symbol = alias or qualified.rsplit(".", 1)[-1]
        # Kotlin delegation invokes these operator functions implicitly.
        if symbol in {"getValue", "setValue"} and re.search(r"\bby\b", non_import):
            continue
        if not re.search(r"\b" + re.escape(symbol) + r"\b", non_import):
            unused_imports.append(f"{path.relative_to(ROOT)}: {line.strip()}")
check(f"no obvious unused Kotlin imports ({len(unused_imports)} candidates)", not unused_imports)
if unused_imports:
    for line in unused_imports:
        print("  " + line)

# Kotlin files: report obvious unfinished implementation markers as a conservative dead-code proxy.
unfinished: list[str] = []
for path in kt_files:
    text = path.read_text(encoding="utf-8")
    if re.search(r"\bTODO\s*\(|\bNotImplementedError\s*\(|throw\s+UnsupportedOperationException\s*\(\s*['\"]not implemented", text, re.IGNORECASE):
        unfinished.append(str(path.relative_to(ROOT)))
check("no obvious TODO()/NotImplementedError unfinished code markers", not unfinished)
if unfinished:
    for line in unfinished:
        print("  " + line)

# Conservative top-level private declaration scan. A declaration is a candidate
# only when its name appears nowhere else in any production/test Kotlin code.
combined_kotlin = "\n".join(mask_kotlin_comments_and_strings(p.read_text(encoding="utf-8")) for p in kt_files)
private_declaration_pattern = re.compile(
    r"^\s*private\s+(?:(?:inline|suspend|tailrec|operator|override|open|final|abstract|const|lateinit|external|infix|data|sealed|enum|annotation)\s+)*(?:fun|val|var|class|object|interface|enum\s+class|data\s+class)\s+([A-Za-z_][A-Za-z0-9_]*)",
    re.MULTILINE,
)
unreferenced_private: list[str] = []
for path in kt_files:
    code = mask_kotlin_comments_and_strings(path.read_text(encoding="utf-8"))
    for match in private_declaration_pattern.finditer(code):
        name = match.group(1)
        mentions = len(re.findall(r"\b" + re.escape(name) + r"\b", combined_kotlin))
        if mentions <= 1:
            unreferenced_private.append(f"{path.relative_to(ROOT)}: {name}")
check(f"no obviously unreferenced private declarations ({len(unreferenced_private)} candidates)", not unreferenced_private)
if unreferenced_private:
    for entry in unreferenced_private:
        print("  " + entry)

# XML well-formedness + local resource references.
xml_files = sorted((ROOT / "app/src/main").rglob("*.xml"))
parsed_roots: dict[Path, ET.Element] = {}
xml_parse_ok = True
for path in xml_files:
    try:
        parsed_roots[path] = ET.parse(path).getroot()
    except ET.ParseError as exc:
        xml_parse_ok = False
        print(f"  XML parse error: {path.relative_to(ROOT)}: {exc}")
check(f"all {len(xml_files)} Android XML files are well-formed", xml_parse_ok)

res_root = ROOT / "app/src/main/res"
resources: dict[str, set[str]] = {}
for path in res_root.rglob("*"):
    if not path.is_file():
        continue
    parent = path.parent.name.split("-", 1)[0]
    if parent == "values":
        try:
            root_el = ET.parse(path).getroot()
        except ET.ParseError:
            continue
        for child in list(root_el):
            name = child.attrib.get("name")
            if name:
                resources.setdefault(child.tag, set()).add(name)
        continue
    resources.setdefault(parent, set()).add(path.stem)
# Android IDs declared with @+id are generated dynamically; collect them too.
all_xml_text = "\n".join(p.read_text(encoding="utf-8") for p in xml_files)
resources.setdefault("id", set()).update(re.findall(r"@\+id/([A-Za-z_][\w]*)", all_xml_text))

broken_refs: list[str] = []
used_resources: dict[str, set[str]] = {}
ref_re = re.compile(r"@(?P<type>[A-Za-z_][\w]*)/(?P<name>[A-Za-z_][\w.]*)")
for path in xml_files:
    content = path.read_text(encoding="utf-8")
    for m in ref_re.finditer(content):
        typ, name = m.group("type", "name")
        if typ in {"android", "null", "empty"}:
            continue
        if name in resources.get(typ, set()):
            used_resources.setdefault(typ, set()).add(name)
            continue
        # Material3 style resources are supplied by the Compose Material3 dependency.
        if typ == "style" and name.startswith("Theme.Material3."):
            continue
        broken_refs.append(f"{path.relative_to(ROOT)}: @{typ}/{name}")

# References into the app's generated R class must resolve to a declared local resource.
r_re = re.compile(r"(?<![\w.])R\.(drawable|mipmap|string|style|xml|color|font|raw|layout|id|integer|bool|dimen|array|plurals)\.([A-Za-z_][\w]*)")
for path in kt_files:
    content = mask_kotlin_comments_and_strings(path.read_text(encoding="utf-8"))
    for m in r_re.finditer(content):
        typ, name = m.groups()
        if name not in resources.get(typ, set()):
            broken_refs.append(f"{path.relative_to(ROOT)}: R.{typ}.{name}")
        else:
            used_resources.setdefault(typ, set()).add(name)
check(f"all local XML and Kotlin resource references resolve ({len(broken_refs)} broken refs)", not broken_refs)
if broken_refs:
    for ref in broken_refs:
        print("  " + ref)
unused_resources = [f"{typ}/{name}" for typ, names in resources.items() for name in names if name not in used_resources.get(typ, set())]
check(f"no unreferenced app resources ({len(unused_resources)} candidates)", not unused_resources)
if unused_resources:
    for resource in unused_resources:
        print("  " + resource)

# Manifest/icon and RPM offsets are critical preserved release details.
manifest = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
check("manifest references both adaptive launcher icons", 'android:icon="@mipmap/ic_launcher"' in manifest and 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest)
legacy_raster_icons = [str(p.relative_to(ROOT)) for p in res_root.rglob("*") if p.is_file() and re.match(r"ic_launcher(?:_round)?\.(?:png|webp|jpg|jpeg)", p.name, re.IGNORECASE)]
check("no unused legacy raster launcher icons exist", not legacy_raster_icons)
if legacy_raster_icons:
    print("  " + "\n  ".join(legacy_raster_icons))
gauges = (ROOT / "app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt").read_text(encoding="utf-8")
check("RPM title remains -5.dp and RPM readout remains 26.dp", re.search(r"if \(widget\.pidType == PidType\.RPM\) \(-5\)\.dp else 0\.dp", gauges) is not None and re.search(r"if \(widget\.pidType == PidType\.RPM\) Modifier\.offset\(y = 26\.dp\)", gauges) is not None)

# The wrapper is absent by inheritance; don't hide it, make sure README calls it out.
wrapper_dir = ROOT / "gradle/wrapper"
wrapper_present = all((ROOT / name).is_file() for name in ("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar"))
check("missing wrapper launch files are transparently documented", wrapper_present or ("does not include" in readme and "gradle wrapper --gradle-version 9.9.4" in readme))

failed = [name for name, ok in checks if not ok]
print(f"\n{len(checks) - len(failed)}/{len(checks)} repository hygiene checks passed")
if failed:
    print("Failed checks: " + "; ".join(failed), file=sys.stderr)
    sys.exit(1)
sys.exit(0)
