#!/usr/bin/env python3
"""Checks that every class a ProGuard/R8 rule kept by its package on the monolith is still kept.

A rule like "-keep class com.melanoxy.noteelus.data.capture.** { *; }" names a package. When a
file of that package moves to a module, its classes change package and the rule silently stops
covering them: the debug build and the tests still pass, and the release build strips or renames
a JNA binding or a @Serializable model. modtool.py rename follows class names, not such patterns.

For each file now in a module, git gives the first path it had in the app. If that path was under
a package the monolith kept, its classes must still be kept: by a pattern on their new package, or
by a rule for each of them. Prints what is not, with the rules to add. Exit code 1 when any.

    python3 tools/modularize/proguard_check.py
"""
import collections
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = "kotlin/com/melanoxy/noteelus/"
PACKAGE = "com.melanoxy.noteelus."
# The packages the two rule files kept whole before the split (main at 00042c2ab), and the
# source sets that reach each build
KEPT = {
    "composeApp/proguard-desktop.pro": (("data/keychain", "data/agenda", "data/capture", "data/mcp", "data/semantic", "data/whiteboard"),
                                        ("commonMain", "nonWebMain", "desktopMain")),
    "androidApp/proguard-rules.pro": (("data/keychain", "data/agenda", "data/whiteboard"),
                                      ("commonMain", "nonWebMain", "androidMain")),
}
DECLARED = re.compile(r"(?m)^(?:(?:public|internal|private|data|sealed|abstract|open|enum|annotation|value|fun|expect|actual)\s+)*(?:class|interface|object)\s+(\w+)")
TOP_LEVEL = re.compile(r"(?m)^(?:(?:public|internal|private|const|inline|suspend|expect|actual|lateinit|tailrec|operator|infix)\s+)*(?:fun|val|var)\s")


def first_app_path(path):
    """The first path a file had inside the app module's package tree, or None"""
    out = subprocess.run(["git", "log", "--follow", "--name-only", "--format=", "--", str(path)],
                         capture_output=True, text=True, cwd=ROOT).stdout.split()
    inside = [name for name in out if name.startswith("composeApp/src/") and BASE in name]
    return inside[-1].split(BASE, 1)[1] if inside else None


def main():
    files = [path.relative_to(ROOT) for group in ("core", "data", "feature") for path in (ROOT / group).glob("*/src/*/kotlin/**/*.kt")]
    origin = {}
    for path in files:
        if not path.parts[3].endswith("Test"):
            origin[path] = first_app_path(path)
    missing = 0
    for rules_file, (kept, source_sets) in KEPT.items():
        rules = (ROOT / rules_file).read_text()
        patterns = re.findall(r"-keep class " + re.escape(PACKAGE) + r"([\w.]+)\.\*\* \{ \*; \}", rules)
        named = set(re.findall(r"-keep class " + re.escape(PACKAGE) + r"([\w.$]+) \{ \*; \}", rules))
        wanted = collections.defaultdict(list)
        for path, first in sorted(origin.items()):
            if first is None or path.parts[3] not in source_sets or not any(first.startswith(k + "/") for k in kept):
                continue
            package = str(path).split(BASE, 1)[1].rsplit("/", 1)[0].replace("/", ".")
            if any(package == p or package.startswith(p + ".") for p in patterns):
                continue
            text = (ROOT / path).read_text(encoding="utf-8")
            classes = DECLARED.findall(text)
            if TOP_LEVEL.search(text):
                classes.append(path.name.removesuffix(".kt").replace(".", "_") + "Kt")
            lacking = [name for name in classes if f"{package}.{name}" not in named]
            if lacking:
                wanted[rules_file].append((path, package, lacking))
        for rules_file, found in wanted.items():
            print(f"{rules_file}: {len(found)} files whose classes were kept and are not any more")
            for path, package, lacking in found:
                print(f"   {path}")
                for name in lacking:
                    print(f"-keep class {PACKAGE}{package}.{name} {{ *; }}")
                    print(f"-keep class {PACKAGE}{package}.{name}$* {{ *; }}")
                missing += 1
    print("every class the monolith kept by its package is still kept" if not missing else f"{missing} files to cover")
    sys.exit(1 if missing else 0)


if __name__ == "__main__":
    main()
