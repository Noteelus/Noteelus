#!/usr/bin/env python3
"""The tool of the composeApp split: reads the Kotlin sources of every Gradle module, builds the
graph of which file uses which, and does the mechanical part of moving a set of files to a module
of their own.

    modtool.py check                 the whole map of tools/modularize/modules.json against the graph
    modtool.py plan   :core:common   what moving this module takes: its files, what blocks it
    modtool.py move   :core:common   git mv its files into the module's folder, contents untouched
    modtool.py rename                package lines made to match the folders, every reference followed
    modtool.py public [--apply]      internal declarations another module now uses, made public
    modtool.py unseal <build log>    the same from the compiler's errors: members of classes too
    modtool.py smartcast <build log> writes out the smart casts the compiler refuses across modules
    modtool.py uses   <name>...      who uses these top-level names (to decide where one belongs)

The graph is read from the text, not compiled: a file uses another when it imports one of its
top-level names, or names one that its own package or a star import makes visible. That sees a
little too much (a local variable named like a function of the package) and misses operators used
by their sign. The compiler has the last word: this tool only gets the build close to it.
"""
import collections
import json
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True, check=True).stdout.strip())
BASE = "com.melanoxy.noteelus"
MAP = ROOT / "tools/modularize/modules.json"
APP = ":composeApp"

MODIFIERS = "public|internal|private|expect|actual|data|sealed|enum|value|annotation|abstract|open|inline|infix|operator|suspend|const|lateinit|tailrec|external|fun|override|final"
DECLARATION = re.compile(
    r"^((?:@[\w.:]+(?:\([^)]*\))?\s+)*(?:(?:" + MODIFIERS + r")\s+)*)"
    r"(class|interface|object|fun|val|var|typealias)\s+(?:<[^>]*>\s+)?(?:[\w.<>?, *]+\.)?`?(\w+)`?"
)
IMPORT = re.compile(r"^import\s+([\w.`]+?)(\.\*)?(?:\s+as\s+(\w+))?\s*$", re.M)
PACKAGE = re.compile(r"^package\s+([\w.`]+)", re.M)
FULL_NAME = re.compile(r"\b" + re.escape(BASE) + r"(?:\.[A-Za-z_]\w*)+")


class Source:
    """One Kotlin file: where it is, what it declares at top level, what it names"""

    def __init__(self, path, module, source_set):
        self.path, self.module, self.set = path, module, source_set
        self.text = (ROOT / path).read_text(encoding="utf-8")
        found = PACKAGE.search(self.text)
        self.package = found.group(1) if found else ""
        self.names = {}  # top-level name -> "private" | "internal" | "public"
        for line in self.text.split("\n"):
            if not line or line[0] in " \t}/*":
                continue
            declared = DECLARATION.match(line)
            if declared:
                words = declared.group(1).split()
                visibility = "private" if "private" in words else "internal" if "internal" in words else "public"
                # An overloaded name is as visible as its most visible declaration
                if self.names.get(declared.group(3)) != "public":
                    self.names[declared.group(3)] = visibility if self.names.get(declared.group(3)) != "internal" or visibility == "public" else "internal"
        self.imports = [(m.group(1).replace("`", ""), bool(m.group(2)), m.group(3)) for m in IMPORT.finditer(self.text)]
        body = re.sub(r"^(import|package)\s.*$", "", self.text, flags=re.M)
        body = re.sub(r"//.*$", "", body, flags=re.M)
        self.tokens = set(re.findall(r"[A-Za-z_]\w*", body))
        self.full_names = set(FULL_NAME.findall(body))
        self.lines = self.text.count("\n") + 1

    @property
    def is_test(self):
        return self.set.endswith("Test")

    @property
    def shared(self):
        return {name for name, visibility in self.names.items() if visibility != "private"}

    @property
    def folder_package(self):
        """The package the file's folder stands for: src/<set>/kotlin/a/b/File.kt gives a.b"""
        parts = pathlib.Path(self.path).parts
        at = parts.index("kotlin") if "kotlin" in parts else parts.index("java")
        return ".".join(parts[at + 1:-1])


def gradle_modules():
    """Gradle path -> folder, as settings.gradle.kts includes them"""
    included = " ".join(re.findall(r"include\(([^)]*)\)", (ROOT / "settings.gradle.kts").read_text()))
    return {path: path[1:].replace(":", "/") for path in re.findall(r'"(:[\w:-]+)"', included)}


def read_sources():
    sources = {}
    for module, folder in gradle_modules().items():
        src = ROOT / folder / "src"
        if not src.is_dir():
            continue
        for source_set in sorted(p.name for p in src.iterdir() if p.is_dir()):
            for kind in ("kotlin", "java"):
                for file in sorted((src / source_set / kind).rglob("*.kt")) if (src / source_set / kind).is_dir() else []:
                    path = str(file.relative_to(ROOT))
                    sources[path] = Source(path, module, source_set)
    return sources


def sees(user, used):
    """Whether a file of one source set can name a declaration of another, whatever the module"""
    a, b = user.set, used.set
    if b == "commonMain" or user.path == used.path:
        return True
    if b.endswith("Test"):
        return a == b and (user.module == used.module)
    if a == b:
        return True
    if b == "nonWebMain":
        return a in ("desktopMain", "androidMain", "iosMain", "desktopTest", "iosTest", "main")
    return (a, b) in (("desktopTest", "desktopMain"), ("iosTest", "iosMain"), ("main", "androidMain"))


class Graph:
    def __init__(self):
        self.sources = read_sources()
        self.by_name = collections.defaultdict(set)  # (package, name) -> paths that declare it for others
        for path, source in self.sources.items():
            for name in source.shared:
                self.by_name[(source.package, name)].add(path)
        self.packages = {source.package for source in self.sources.values()}
        self.uses = collections.defaultdict(lambda: collections.defaultdict(set))  # user -> used -> names
        for path, source in self.sources.items():
            for package, name in self.named_by(source):
                for other in self.by_name.get((package, name), ()):
                    if other != path and sees(source, self.sources[other]):
                        self.uses[path][other].add(name)

    def split(self, full):
        """a.b.C.d -> (a.b, C): the longest package that starts the name, and the name after it"""
        parts = full.split(".")
        for cut in range(len(parts) - 1, 0, -1):
            if ".".join(parts[:cut]) in self.packages:
                return ".".join(parts[:cut]), parts[cut]
        return None

    def named_by(self, source):
        """The (package, name) pairs a file names: its imports, its package's names, full names"""
        pairs = set()
        open_packages = [source.package]
        for imported, star, _alias in source.imports:
            if not imported.startswith(BASE):
                continue
            if star:
                open_packages.append(imported)
            elif self.split(imported):
                pairs.add(self.split(imported))
        for full in source.full_names:
            if self.split(full):
                pairs.add(self.split(full))
        for package in open_packages:
            for name in source.tokens:
                if (package, name) in self.by_name and not (package == source.package and name in source.names):
                    pairs.add((package, name))
        return pairs


class Map:
    """tools/modularize/modules.json: the modules in the order they are cut out, and what each takes"""

    def __init__(self, graph):
        self.graph = graph
        self.modules = json.loads(MAP.read_text())["modules"]
        # Files a package rule would take that stay in the app: its own shell, or a later stage
        self.stay = set(json.loads(MAP.read_text()).get("stay", ()))
        self.rank = {module["path"]: index for index, module in enumerate(self.modules)}
        self.rank[APP] = len(self.modules)
        for path in gradle_modules():
            # What is not in the map and is not the shared app is an app of its own, above it
            self.rank.setdefault(path, len(self.modules) + 1)
        self.by_path = {module["path"]: module for module in self.modules}
        self.by_file = {name: module["path"] for module in self.modules for name in module.get("files", {})}
        self.by_prefix = {prefix: module["path"] for module in self.modules for prefix in module.get("take", {})}
        self._homes = {}

    def package_rule(self, source):
        """(module, old prefix, new sub-package) the map gives a file by its name or its package"""
        # A single file is named by its path under the app's package: "Platform.kt" is the one
        # of the root package, "ui/screens/settings/AppVersion.kt" one of a sub-package
        name = source.path.split("/kotlin/" + BASE.replace(".", "/") + "/", 1)[-1]
        if name in self.stay:
            return APP, None, None
        if name in self.by_file:
            module = self.by_file[name]
            return module, None, self.by_path[module]["files"][name]
        relative = source.package[len(BASE) + 1:] if source.package.startswith(BASE + ".") else ""
        best = None
        for prefix, module in self.by_prefix.items():
            if relative == prefix or relative.startswith(prefix + "."):
                if best is None or len(prefix) > len(best[0]):
                    best = (prefix, module)
        if best is None:
            return APP, None, None
        return best[1], best[0], self.by_path[best[1]]["take"][best[0]]

    def home(self, path):
        """The module a file belongs to: where it already is, or where the map sends it. A test
        goes with its package unless it needs something higher, and then it goes up to it."""
        if path in self._homes:
            return self._homes[path]
        source = self.graph.sources[path]
        if source.module != APP:
            home = source.module
        else:
            home, prefix, _sub = self.package_rule(source)
            # A file the map names goes where the map says: a use read by its name alone (two
            # functions called "type") must not carry it elsewhere
            named = prefix is None and home != APP
            if source.is_test and not named:
                self._homes[path] = home  # a helper two tests share: no endless walk
                for used in self.graph.uses.get(path, ()):
                    other = self.home(used)
                    # What the tests share (:testing:...) is above nothing: a test that uses it stays
                    if other.startswith(":testing:"):
                        continue
                    if self.rank.get(other, len(self.modules)) > self.rank.get(home, len(self.modules)):
                        home = other
        self._homes[path] = home
        return home

    def new_package(self, source, module_path):
        module = self.by_path[module_path]
        rule_module, prefix, sub = self.package_rule(source)
        root = BASE + "." + module["package"] if module["package"] else BASE
        if rule_module != module_path:
            # A test that came up here from a lower package: the module's own package, since a
            # file's package starts with its module's
            return root
        relative = source.package[len(BASE) + 1:] if source.package.startswith(BASE + ".") else ""
        rest = "" if prefix is None else relative[len(prefix):].lstrip(".")
        return ".".join(part for part in (root, sub, rest) if part)


def short(path):
    parts = pathlib.Path(path).parts
    return f"{parts[parts.index('src') + 1][:3]}:{parts[-1]}"


def check(graph, layout, wanted=None):
    files, lines = collections.Counter(), collections.Counter()
    tests = collections.Counter()
    for path, source in graph.sources.items():
        home = layout.home(path)
        if source.is_test:
            tests[home] += 1
        else:
            files[home] += 1
            lines[home] += source.lines
    print("MODULES, in the order they are cut out (main files, lines, tests that follow)")
    for module in sorted(layout.rank, key=layout.rank.get):
        print(f"  {layout.rank[module]:>2} {module:24} {files[module]:4} files {lines[module]:7} lines {tests[module]:4} tests")
    wrong = collections.defaultdict(list)
    for user, used in graph.uses.items():
        if graph.sources[user].is_test:
            continue
        for other, names in used.items():
            if graph.sources[other].is_test:
                continue
            a, b = layout.home(user), layout.home(other)
            if a != b and layout.rank[b] > layout.rank[a]:
                wrong[(a, b)].append((user, other, names))
    total = sum(len(edges) for edges in wrong.values())
    print(f"\nUSES THAT GO UP: {total} (a lower module naming a higher one)")
    for (a, b), edges in sorted(wrong.items(), key=lambda item: -len(item[1])):
        if wanted and wanted not in (a, b):
            continue
        print(f"\n## {a} -> {b}: {len(edges)}")
        by_used = collections.defaultdict(lambda: (set(), set()))
        for user, other, names in edges:
            by_used[other][0].update(names)
            by_used[other][1].add(short(user))
        for other, (names, users) in sorted(by_used.items(), key=lambda item: -len(item[1][1])):
            print(f"     {short(other)} {sorted(names)[:7]}  <- {len(users)}: {sorted(users)[:4]}")
    return total


def selection(graph, layout, module):
    return sorted(path for path, source in graph.sources.items() if source.module == APP and layout.home(path) == module)


def plan(graph, layout, module):
    chosen = selection(graph, layout, module)
    inside = set(chosen)
    by_set = collections.Counter(graph.sources[path].set for path in chosen)
    print(f"{module}: {len(chosen)} files, {sum(graph.sources[p].lines for p in chosen)} lines  {dict(by_set)}")
    blockers = collections.defaultdict(lambda: (set(), set()))
    needs = collections.Counter()
    for path in chosen:
        for other, names in graph.uses.get(path, {}).items():
            if other in inside:
                continue
            home = layout.home(other)
            # What the tests share moves with the module whose tests use it, wherever the map ranks it
            shared = graph.sources[path].is_test and home.startswith(":testing:")
            if graph.sources[other].module == APP and not shared and not (graph.sources[path].is_test and layout.rank[home] <= layout.rank[module]):
                # Still in the app: nothing a module is made of may name it
                if not graph.sources[path].is_test or layout.rank[home] > layout.rank[module]:
                    blockers[other][0].update(names)
                    blockers[other][1].add(short(path))
                    continue
            needs[home] += 1
    print("needs:", ", ".join(f"{m} ({n})" for m, n in sorted(needs.items(), key=lambda item: layout.rank[item[0]])) or "nothing")
    print(f"BLOCKED BY {len(blockers)} files still in the app:")
    for other, (names, users) in sorted(blockers.items(), key=lambda item: -len(item[1][1])):
        print(f"   {short(other)} ({layout.home(other)}) {sorted(names)[:8]} <- {len(users)}: {sorted(users)[:5]}")
    libraries = collections.defaultdict(collections.Counter)
    for path in chosen:
        source = graph.sources[path]
        for imported, _star, _alias in source.imports:
            if not imported.startswith(BASE) and not imported.startswith(("kotlin.", "java.", "javax.", "kotlinx.cinterop", "platform.")):
                libraries[source.set][".".join(imported.split(".")[:3])] += 1
    print("libraries named, by source set:")
    for source_set, found in sorted(libraries.items()):
        print(f"   {source_set}: " + ", ".join(f"{name} ({n})" for name, n in found.most_common()))
    inner = collections.Counter()
    for user, used in graph.uses.items():
        if user in inside:
            continue
        for other, names in used.items():
            if other in inside:
                inner.update(n for n in names if graph.sources[other].names.get(n) == "internal")
    print(f"internal names used from outside: {len(inner)} {sorted(inner)[:12]}")
    # A test's helper is seen by the tests of its own module only: the tests that stay behind
    # and use one that leaves have to get it another way
    left = collections.defaultdict(lambda: (set(), set()))
    for user, used in graph.uses.items():
        if user in inside or not graph.sources[user].is_test:
            continue
        for other, names in used.items():
            if other in inside and graph.sources[other].is_test:
                left[other][0].update(names)
                left[other][1].add(short(user))
    print(f"TEST HELPERS that leave, used by tests that stay: {len(left)}")
    for other, (names, users) in sorted(left.items(), key=lambda item: -len(item[1][1])):
        print(f"   {short(other)} {sorted(names)[:8]} <- {len(users)}: {sorted(users)[:6]}")
    return chosen, blockers


def git(*arguments):
    subprocess.run(["git", *arguments], cwd=ROOT, check=True)


def move(graph, layout, module):
    chosen, blockers = plan(graph, layout, module)
    if blockers and "--force" not in sys.argv:
        sys.exit("Not moved: break what blocks it first (or --force)")
    folder = gradle_modules().get(module) or module[1:].replace(":", "/")
    moved = 0
    for path in chosen:
        source = graph.sources[path]
        package = layout.new_package(source, module)
        target = pathlib.Path(folder) / "src" / source.set / "kotlin" / package.replace(".", "/") / pathlib.Path(path).name
        (ROOT / target).parent.mkdir(parents=True, exist_ok=True)
        git("add", path)  # a file just split off another is not yet known to git
        git("mv", path, str(target))
        moved += 1
    print(f"moved {moved} files to {folder}/ (contents untouched: run 'rename' next)")


def add_imports(text, wanted):
    lines = text.split("\n")
    present = {line[7:].strip() for line in lines if line.startswith("import ")}
    for new in sorted(set(wanted) - present):
        at = [i for i, line in enumerate(lines) if line.startswith("import ")]
        if not at:
            package_line = next((i for i, line in enumerate(lines) if line.startswith("package ")), -1)
            lines[package_line + 1:package_line + 1] = ["", "import " + new]
            continue
        position = next((i for i in at if lines[i][7:].strip() > new), at[-1] + 1)
        lines.insert(position, "import " + new)
    return "\n".join(lines)


TEXT_KINDS = {".pro", ".xml", ".sh", ".ps1", ".java", ".txt", ".kts", ".py", ".nsi"}


def text_files():
    """Files that name a class as text: build files, ProGuard rules, the manifest, the tools"""
    listed = subprocess.run(["git", "ls-files"], cwd=ROOT, capture_output=True, text=True, check=True).stdout.split("\n")
    skipped = ("docs/", "site/", "tools/modularize/", ".claude/")
    return [p for p in listed if p and not p.startswith(skipped) and pathlib.Path(p).suffix in TEXT_KINDS and "/composeResources/" not in p]


def rename(graph):
    sources = graph.sources
    # The app's own files too, since its last stage: what is left of it lives under app.*
    new_package = {path: s.folder_package for path, s in sources.items()}
    moved = {path for path, s in sources.items() if new_package[path] != s.package}
    if not moved:
        print("Every package already matches its folder")
        return tidy(graph)
    # Where each shared name goes. A name declared in several files (expect and actual, overloads)
    # has to go to one place
    goes = {}
    for (package, name), declaring in graph.by_name.items():
        targets = {new_package[path] for path in declaring}
        if targets != {package}:
            if len(targets) > 1:
                sys.exit(f"{package}.{name} is declared in files that go to different packages: {sorted(declaring)}")
            goes[(package, name)] = targets.pop()
    alive = set(new_package.values())

    def followed(full):
        """A full name with its package replaced, when what it names has moved"""
        parts = full.split(".")
        for cut in range(len(parts) - 1, 0, -1):
            key = (".".join(parts[:cut]), parts[cut])
            if key in goes:
                return ".".join([goes[key]] + parts[cut:])
        return full

    changed = 0
    for path, source in sources.items():
        text = source.text
        mine = new_package[path]
        wanted = []
        explicit = {(alias or imported.split(".")[-1]) for imported, star, alias in source.imports if not star}
        out = []
        for line in text.split("\n"):
            found = IMPORT.match(line)
            if line.startswith("package ") and path in moved:
                line = "package " + mine
            elif found and found.group(1).startswith(BASE):
                imported = found.group(1).replace("`", "")
                if found.group(2):
                    # A star import: what it gave and has moved is imported by name; the star
                    # itself goes when its package is gone
                    for name in source.tokens:
                        if (imported, name) in goes and goes[(imported, name)] != mine and name not in explicit:
                            wanted.append(f"{goes[(imported, name)]}.{name}")
                    if imported not in alive and not any(p.startswith(imported + ".") for p in alive):
                        continue
                else:
                    target = followed(imported)
                    if target != imported:
                        if not found.group(3) and target == f"{mine}.{imported.split('.')[-1]}":
                            continue  # now in the file's own package
                        line = "import " + target + (f" as {found.group(3)}" if found.group(3) else "")
            elif BASE in line:
                line = FULL_NAME.sub(lambda m: followed(m.group(0)), line)
            out.append(line)
        # What the file named without importing, because it was in its package, and no longer is
        for name in source.tokens:
            if name in source.names or name in explicit:
                continue
            for other in graph.by_name.get((source.package, name), ()):
                if other != path and sees(source, sources[other]) and new_package[other] != mine:
                    wanted.append(f"{new_package[other]}.{name}")
        result = add_imports("\n".join(out), wanted)
        if result != text:
            (ROOT / path).write_text(result, encoding="utf-8")
            changed += 1
    # Names written as text. A whole package is followed when all of it went to one place
    whole = {}
    for package in {s.package for s in sources.values()}:
        targets = {new_package[p] for p, s in sources.items() if s.package == package}
        if len(targets) == 1 and targets != {package}:
            whole[package] = targets.pop()
    texts = 0
    for path in text_files():
        file = ROOT / path
        try:
            text = file.read_text(encoding="utf-8")
        except (UnicodeDecodeError, FileNotFoundError):
            continue
        if BASE not in text and BASE.replace(".", "/") not in text:
            continue

        def as_text(match):
            full = match.group(0)
            target = followed(full)
            if target != full:
                return target
            # A package named whole ("a.b.**", "import a.b.*;"): the longest moved package first
            for package in sorted(whole, key=len, reverse=True):
                if full == package or full.startswith(package + "."):
                    rest = full[len(package):]
                    # A name of a package under it that still has files (a.b.c.Name when a.b moved
                    # and a.b.c did not) stays as it is
                    parts = rest.split(".")[1:]
                    if any((package + "." + ".".join(parts[:n])) in alive for n in range(1, len(parts) + 1)):
                        return full
                    return whole[package] + rest
            return full

        result = FULL_NAME.sub(as_text, text)
        if result != text:
            file.write_text(result, encoding="utf-8")
            texts += 1
            print("   text:", path)
    print(f"renamed: {len(moved)} files change package, {changed} Kotlin files rewritten, {texts} text files")


def tidy(graph):
    """In the modules already cut out, drops the imports of a file's own package: a file that
    moved next to what it imported no longer needs them"""
    dropped = 0
    for path, source in graph.sources.items():
        if source.module == APP:
            continue
        kept = []
        for line in source.text.split("\n"):
            found = IMPORT.match(line)
            if found and not found.group(2) and not found.group(3):
                package, _, name = found.group(1).rpartition(".")
                if package == source.package and (package, name) in graph.by_name:
                    dropped += 1
                    continue
            kept.append(line)
        if len(kept) != source.text.count("\n") + 1:
            (ROOT / path).write_text("\n".join(kept), encoding="utf-8")
    print(f"{dropped} imports of a file's own package dropped")


def public(graph, apply):
    wanted = collections.defaultdict(set)  # (module, package, name) -> users
    for user, used in graph.uses.items():
        for other, names in used.items():
            a, b = graph.sources[user], graph.sources[other]
            if a.module == b.module:
                continue
            for name in names:
                if b.names.get(name) == "internal":
                    wanted[(b.module, b.package, name)].add(short(user))
    print(f"{len(wanted)} internal names are used from another module")
    for (module, package, name), users in sorted(wanted.items()):
        print(f"   {module} {package[len(BASE) + 1:]}.{name} <- {len(users)}: {sorted(users)[:4]}")
    if not apply:
        return
    opened = 0
    for path, source in graph.sources.items():
        names = {name for (module, package, name) in wanted if module == source.module and package == source.package}
        if not names & set(source.names):
            continue
        out = []
        for line in source.text.split("\n"):
            declared = DECLARATION.match(line) if line and line[0] not in " \t}/*" else None
            if declared and declared.group(3) in names and "internal" in declared.group(1).split():
                line = re.sub(r"\binternal\s+", "", declared.group(1), count=1) + line[len(declared.group(1)):]
                opened += 1
            out.append(line)
        (ROOT / path).write_text("\n".join(out), encoding="utf-8")
    print(f"{opened} declarations made public")


SIGNATURE = re.compile(r"(?:fun(?:\s*<[^>]*>)?\s+(?:[\w.<>?, ]+\.)?|class\s+|interface\s+|object\s+|va[lr]\s+(?:[\w.<>?, ]+\.)?|typealias\s+)(\w+)")
NOT_VISIBLE = re.compile(r"^e: file://\S+ Cannot access '(.+?)': it is internal in (?:'([\w.]+)'|file)")
EXPOSED = re.compile(r"^e: file://(\S+?):\d+:\d+ '(?:public|protected)' .*? exposes its 'internal' .*?'([\w.]+)'\.?\s*$")


def unseal(graph, log):
    """Reads a compiler log: what another module could not reach because it is internal, and the
    internal types a public declaration shows, are made public. Members of classes included,
    which 'public' does not see"""
    names = set()   # (package or class that owns it, name)
    for line in pathlib.Path(log).read_text(errors="replace").split("\n"):
        hidden = NOT_VISIBLE.match(line)
        if hidden:
            found = SIGNATURE.search(hidden.group(1))
            if hidden.group(1).startswith("constructor"):
                made = re.search(r"\):\s*([\w.]+)", hidden.group(1))
                names.add((hidden.group(2) or (made.group(1) if made else ""), "constructor"))
            elif found:
                names.add((hidden.group(2) or "", found.group(1)))
            continue
        shown = EXPOSED.match(line)
        if shown:
            names.add(("", shown.group(2).split(".")[-1]))
    changed = 0
    for owner, name in sorted(names):
        opened = 0
        declaration = re.compile(
            r"(?m)^(\s*)((?:@\w+(?:\([^)]*\))?\s+)*)internal\s+((?:(?:" + MODIFIERS + r")\s+)*(?:fun(?:\s*<[^>]*>)?\s+(?:[\w.<>?, ]+\.)?|class\s+|interface\s+|object\s+|va[lr]\s+(?:[\w.<>?, ]+\.)?|typealias\s+)" + re.escape(name) + r"\b)")
        owner = owner.removesuffix(".Companion")
        holder = owner.split(".")[-1] if owner else None
        if name == "constructor":
            # The error names the class the constructor makes, at the end of its signature
            declaration = re.compile(r"(?m)(\bclass\s+\w+(?:<[^>]*>)?)\s+internal\s+constructor\(|^(\s*)internal\s+(constructor\()")
        for path, source in graph.sources.items():
            if source.module == APP:
                continue
            if owner and not (owner.startswith(source.package) and re.search(r"\b(?:class|interface|object)\s+" + re.escape(holder) + r"\b", source.text)):
                continue
            text = (ROOT / path).read_text(encoding="utf-8")
            if name == "constructor":
                replaced = declaration.sub(lambda m: m.group(1) + "(" if m.group(1) else m.group(2) + m.group(3), text)
            else:
                replaced = declaration.sub(lambda m: m.group(1) + m.group(2) + m.group(3), text)
            if replaced != text:
                (ROOT / path).write_text(replaced, encoding="utf-8")
                opened += 1
        print(f"   {owner + '.' if owner else ''}{name}: {'public in ' + str(opened) + ' files' if opened else 'NOT FOUND'}")
        changed += opened
    print(f"{len(names)} names read from the log, {changed} files changed")


SMART_CAST = re.compile(r"^e: file://(.+?):(\d+):(\d+) Smart cast to '(.+?)' is impossible, because '(.+?)' is a public API property")


def smartcast(graph, log):
    """Reads a compiler log: a property of another module is no longer smart cast after its
    check ("if (note.id != null) open(note.id)"). The value is the same as before the split, so
    the use says what the check proved: "note.id!!" for a null check, "(x.state as T)" for a type
    check. Nothing else is touched"""
    sites = collections.defaultdict(set)   # file -> (line, column, type, property)
    for line in pathlib.Path(log).read_text(errors="replace").split("\n"):
        found = SMART_CAST.match(line)
        if found:
            sites[found.group(1)].add((int(found.group(2)), int(found.group(3)), found.group(4), found.group(5)))
    # A property declared nullable somewhere with that type: the check was a null check
    nullable = collections.defaultdict(set)
    declared = re.compile(r"\bva[lr]\s+(?:[\w.<>?, ]+\.)?(\w+)\s*:\s*([\w.<>, ]+?)\?\s*(?:[=,)\n{]|$)", re.M)
    for source in graph.sources.values():
        for name, kind in declared.findall(source.text):
            nullable[name].add(kind.split("<")[0].split(".")[-1].strip())
    fixed = missed = 0
    for path, found in sorted(sites.items()):
        lines = pathlib.Path(path).read_text(encoding="utf-8").split("\n")
        # From the right, so that a column on the same line still points where the compiler said
        for number, column, kind, name in sorted(found, reverse=True):
            text = lines[number - 1]
            use = re.compile(r"(?:[\w)\]]+\??\.)*?\b" + re.escape(name) + r"\b(?!\s*[!(])").match(text, column - 1)
            if not use:
                print(f"   NOT FIXED {short(path)}:{number} {name}: {text.strip()[:90]}")
                missed += 1
                continue
            simple = kind.split("<")[0].split(".")[-1]
            if simple in nullable.get(name, ()) or kind == "Any":
                replaced = use.group(0) + "!!"
            else:
                replaced = "(" + use.group(0) + " as " + kind + ")"
            lines[number - 1] = text[:use.start()] + replaced + text[use.end():]
            fixed += 1
        pathlib.Path(path).write_text("\n".join(lines), encoding="utf-8")
    print(f"{fixed} smart casts written out, {missed} left to do by hand")


def uses(graph, layout, names):
    for name in names:
        for (package, declared), paths in sorted(graph.by_name.items()):
            if declared != name:
                continue
            for path in sorted(paths):
                users = collections.Counter(layout.home(user) for user, used in graph.uses.items() if name in used.get(path, ()))
                print(f"{package[len(BASE) + 1:]}.{name} in {short(path)} (home {layout.home(path)}, {graph.sources[path].names[name]}) used by {dict(users)}")


def main():
    command = sys.argv[1] if len(sys.argv) > 1 else "check"
    arguments = [a for a in sys.argv[2:] if not a.startswith("--")]
    graph = Graph()
    edges = sum(len(used) for used in graph.uses.values())
    print(f"{len(graph.sources)} files, {edges} uses between files")
    if command == "rename":
        return rename(graph)
    if command == "public":
        return public(graph, "--apply" in sys.argv)
    if command == "unseal":
        return unseal(graph, arguments[0])
    if command == "smartcast":
        return smartcast(graph, arguments[0])
    layout = Map(graph)
    if command == "check":
        check(graph, layout, arguments[0] if arguments else None)
    elif command == "plan":
        plan(graph, layout, arguments[0])
    elif command == "move":
        move(graph, layout, arguments[0])
    elif command == "uses":
        uses(graph, layout, arguments)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
