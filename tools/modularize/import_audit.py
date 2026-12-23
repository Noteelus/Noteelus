#!/usr/bin/env python3
"""Checks that the split changed what no name stands for: every import a file gained is one of a
declaration it already named before.

Moving a file to another package turns a name it used from its own package into an import. An
explicit import wins over everything else, so a wrong one would compile and quietly call another
function of the same name. For each Kotlin file this compares its imports before the split
(commit BASE) and now:

  - an import it already had, followed to the declaration's new package: expected;
  - a new import of a declaration that was in the file's own package, or in a package it imported
    whole (import a.b.*): the name already stood for it, expected;
  - anything else: listed as UNEXPLAINED;
  - two explicit imports of one simple name where there was one: listed as TWO OF A NAME (the
    compiler picks between them by the arguments, which it did not have to do before).

    python3 tools/modularize/import_audit.py [base commit]
"""
import collections
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True, check=True).stdout.strip())
BASE = sys.argv[1] if len(sys.argv) > 1 else "00042c2ab"
APP = "com.melanoxy.noteelus"
# The resources' accessors were generated in this package before :core:resources
OLD_RES = "noteelus.composeapp.generated.resources"
NEW_RES = APP + ".core.resources"
# What was written by hand during the split, each for a reason its commit gives
BY_HAND = {
    # The tests read the repository through RepoPaths, written at stage 0
    (None, APP + ".testing.fixtures.RepoPaths"),
    # The constants the build generates moved with the code that reads them
    ("WebDriveAuth.kt", APP + ".core.drive.GOOGLE_WEB_CLIENT_ID"),
    # The autofill row's layout is a resource of :data:keychain
    ("NoteelusAutofillService.kt", APP + ".data.keychain.R"),
    # The cipher the test shared with another module's tests is built in the test itself
    ("DriveVideoStreamingTest.kt", APP + ".core.crypto.ContainerCipher"),
    ("DriveVideoStreamingTest.kt", APP + ".core.crypto.platformCipherSuite"),
}
MODIFIERS = "public|internal|private|expect|actual|data|sealed|enum|value|annotation|abstract|open|inline|infix|operator|suspend|const|lateinit|tailrec|external|fun|override|final"
DECLARATION = re.compile(r"^(?:@[\w.:]+(?:\([^)]*\))?\s+)*(?:(?:" + MODIFIERS + r")\s+)*(?:class|interface|object|fun|val|var|typealias)\s+(?:<[^>]*>\s+)?(?:[\w.<>?, *]+\.)?`?(\w+)`?")
IMPORT = re.compile(r"^import\s+([\w.`]+?)(\.\*)?(?:\s+as\s+(\w+))?\s*$", re.M)
PACKAGE = re.compile(r"^package\s+([\w.`]+)", re.M)


def git(*arguments):
    return subprocess.run(["git", *arguments], capture_output=True, text=True, cwd=ROOT, check=True).stdout


class File:
    def __init__(self, text):
        found = PACKAGE.search(text)
        self.package = found.group(1) if found else ""
        self.names = set()
        for line in text.split("\n"):
            if line and line[0] not in " \t}/*":
                declared = DECLARATION.match(line)
                if declared:
                    self.names.add(declared.group(1))
        self.explicit = {}  # full name -> alias or None
        self.stars = set()
        for match in IMPORT.finditer(text):
            name = match.group(1).replace("`", "")
            if match.group(2):
                self.stars.add(name)
            else:
                self.explicit[name] = match.group(3)


def main():
    now_paths = [line for line in git("ls-files", "-co", "--exclude-standard", "*.kt").split("\n") if "/src/" in line and (ROOT / line).is_file()]
    base_paths = [line for line in git("ls-tree", "-r", "--name-only", BASE).split("\n") if line.endswith(".kt") and "/src/" in line]
    # Which file of then each file of now was: git's own rename detection, on the whole tree
    was = {path: path for path in now_paths if path in set(base_paths)}
    gone, came = [], []
    for line in git("diff", "-M40%", "-l0", "--name-status", BASE, "--", "*.kt").split("\n"):
        parts = line.split("\t")
        if parts[0].startswith("R") and len(parts) == 3:
            was[parts[2]] = parts[1]
        elif parts[0] == "D":
            gone.append(parts[1])
        elif parts[0] == "A":
            came.append(parts[1])
    # A file whose imports nearly all changed is not seen as moved: paired by its name, when one
    # file of that name went and one came
    for path in came:
        same = [other for other in gone if other.rsplit("/", 1)[-1] == path.rsplit("/", 1)[-1]]
        if len(same) == 1 and sum(1 for other in came if other.rsplit("/", 1)[-1] == path.rsplit("/", 1)[-1]) == 1:
            was[path] = same[0]
    then = {path: File(git("show", f"{BASE}:{path}")) for path in set(was.values())}
    now = {path: File((ROOT / path).read_text(encoding="utf-8")) for path in now_paths}
    # Where each declaration went: (old package, name) -> new packages
    went = collections.defaultdict(set)
    declared_then = collections.defaultdict(set)  # name -> old packages
    for path, file in then.items():
        for name in file.names:
            declared_then[name].add(file.package)
    for path, file in now.items():
        old = then.get(was.get(path))
        for name in file.names:
            if old is not None and name in old.names:
                went[(old.package, name)].add(file.package)
    # A declaration cut out into a file of its own has no file of then: found by its name
    for path, file in now.items():
        if path in was:
            continue
        for name in file.names:
            for package in declared_then.get(name, ()):
                if not went.get((package, name)) or file.package.rsplit(".", 1)[-1] == package.rsplit(".", 1)[-1] or len(declared_then[name]) == 1:
                    went[(package, name)].add(file.package)
    old_packages = {file.package for file in then.values()}

    def followed(full):
        """The names an import of then may have now"""
        if full.startswith(OLD_RES + "."):
            return {NEW_RES + full[len(OLD_RES):]}
        if not full.startswith(APP):
            return {full}
        parts = full.split(".")
        for cut in range(len(parts) - 1, 0, -1):
            package, name, rest = ".".join(parts[:cut]), parts[cut], parts[cut + 1:]
            if package in old_packages and (package, name) in went:
                return {".".join([new, name, *rest]) for new in went[(package, name)]}
        return {full}

    unexplained, doubles, fresh = [], [], 0
    explained = collections.Counter()
    for path, file in sorted(now.items()):
        old = then.get(was.get(path))
        if old is None:
            fresh += 1
            continue
        expected = set()
        for full in old.explicit:
            expected |= followed(full)
        open_then = {old.package} | old.stars
        for full, alias in file.explicit.items():
            if full in expected:
                explained["kept"] += 1
                continue
            if (None, full) in BY_HAND or (path.rsplit("/", 1)[-1], full) in BY_HAND:
                explained["written by hand, listed"] += 1
                continue
            simple = full.rsplit(".", 1)[-1]
            package = full.rsplit(".", 1)[0]
            origins = {p for (p, n), news in went.items() if n == simple and package in news}
            if full.startswith(NEW_RES + ".") and (OLD_RES in old.stars or old.package == OLD_RES):
                explained["a resource, imported whole before"] += 1
            elif origins & open_then:
                explained["same package before" if old.package in origins else "imported whole before"] += 1
            elif not full.startswith(APP):
                unexplained.append((path, full, "a library's name the file did not import"))
            else:
                unexplained.append((path, full, f"was in {sorted(origins) or '?'}, the file was in {old.package} and opened {sorted(old.stars & old_packages)}"))
        by_simple = collections.defaultdict(list)
        for full, alias in file.explicit.items():
            by_simple[alias or full.rsplit(".", 1)[-1]].append(full)
        old_simple = collections.defaultdict(list)
        for full, alias in old.explicit.items():
            old_simple[alias or full.rsplit(".", 1)[-1]].append(full)
        for simple, fulls in by_simple.items():
            if len(fulls) > 1 and len(old_simple.get(simple, ())) < len(fulls):
                doubles.append((path, simple, fulls, old_simple.get(simple, [])))
    print(f"{len(now)} files now, {len(now) - fresh} followed back to {BASE}, {fresh} new (cut out of another, or written since)")
    print("imports explained: " + ", ".join(f"{count} {kind}" for kind, count in explained.most_common()))
    print(f"\nUNEXPLAINED: {len(unexplained)}")
    for path, full, why in unexplained:
        print(f"   {path.split('/noteelus/', 1)[-1]}: {full}\n      {why}")
    print(f"\nTWO OF A NAME: {len(doubles)}")
    for path, simple, fulls, before in doubles:
        print(f"   {path.split('/noteelus/', 1)[-1]}: {simple} = {fulls}, before {before}")
    sys.exit(1 if unexplained or doubles else 0)


if __name__ == "__main__":
    main()
