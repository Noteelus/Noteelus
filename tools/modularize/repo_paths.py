#!/usr/bin/env python3
"""One-off of stage 0: turns the relative paths the desktop tests read into RepoPaths calls.
Kept for the record of what was rewritten; running it again changes nothing."""
import pathlib, re

TESTS = pathlib.Path("composeApp/src/desktopTest/kotlin")
IMPORT = "import com.melanoxy.noteelus.testing.fixtures.RepoPaths"
RULES = [
    (r'(?:java\.io\.)?File\("src/commonMain/composeResources/([^"]*)"\)', r'RepoPaths.composeResource("\1")'),
    (r'(?:java\.io\.)?File\("src/(?:\w+)/kotlin/com/melanoxy/noteelus/(?:[\w/]+/)?([\w.]+\.kt)"\)', r'RepoPaths.source("\1")'),
    (r'(?:java\.io\.)?File\("(src/desktopTest/resources/[^"]*)"\)', r'RepoPaths.inModule("\1")'),
    (r'(?:java\.io\.)?File\("(schemas/[^"]*)"\)', r'RepoPaths.inModule("\1")'),
    (r'(?:java\.io\.)?File\("\.\./([^"]*)"\)', r'RepoPaths.file("\1")'),
]
changed = 0
for path in sorted(TESTS.rglob("*.kt")):
    text = path.read_text(encoding="utf-8")
    new = text
    for pattern, replacement in RULES:
        new = re.sub(pattern, replacement, new)
    if new == text:
        continue
    if IMPORT not in new and "package com.melanoxy.noteelus.testing.fixtures" not in new:
        imports = [m for m in re.finditer(r"^import .*$", new, re.M)]
        if imports:
            # Kept in alphabetical order when the file's imports are
            after = [m for m in imports if m.group(0) < IMPORT]
            at = after[-1].end() if after else imports[0].start() - 1
            new = new[:at] + "\n" + IMPORT + new[at:] if after else new[:imports[0].start()] + IMPORT + "\n" + new[imports[0].start():]
        else:
            package = re.search(r"^package .*$", new, re.M)
            new = new[:package.end()] + "\n\n" + IMPORT + new[package.end():]
    path.write_text(new, encoding="utf-8")
    changed += 1
    print(path.relative_to(TESTS))
print(changed, "files")
