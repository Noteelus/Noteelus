#!/usr/bin/env python3
"""Writes the SideStore source of Noteelus: the JSON file SideStore reads to offer the app and
its updates on an iPad or an iPhone, without a cable (docs/IOS_INSTALL.md, route 2).

    tools/ios/sidestore_source.py dist/Noteelus-1.0.283-ios-unsigned.ipa
    tools/ios/sidestore_source.py dist/Noteelus-1.0.283-ios-unsigned.ipa --out site/ios/source.json

Everything the source says of a version is read from the .ipa itself, since SideStore refuses a
download whose identifier, version or hash is not what the source announced. The file is written
to dist/ unless --out says otherwise: nothing here puts anything online.

What SideStore expects was read in its code and documentation on 24 December 2026:
- a source needs "name"; an app needs "name", "bundleIdentifier", "developerName",
  "localizedDescription" and "iconURL"; a version needs "version", "date", "downloadURL", "size";
- the update offered is the FIRST version of the list, and only when its "version" is greater
  than the installed one: the newest goes first, and every release raises the version;
- a source is known by its address: the address of this file must never change;
- no "marketplaceID" (SideStore refuses the source), no "screenshots" (an iPad screenshot without
  its size is refused), no "tintColor" (a colour it cannot read is refused).
"""

import argparse
import datetime
import hashlib
import json
import plistlib
import re
import sys
import zipfile
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
SITE = "https://noteelus.github.io"
RELEASES = "https://github.com/Noteelus/noteelus.github.io/releases/download"
SOURCE_IDENTIFIER = "io.github.noteelus.source"
DESCRIPTION = (
    "Noteelus keeps your notes as plain text on your device: an editor on one side, the note "
    "as it reads on the other, with folders, an agenda, whiteboards and optional Google Drive sync."
)


def die(message):
    sys.exit(f"sidestore_source: {message}")


def read_ipa(ipa):
    """What the .ipa says of itself, and what it weighs."""
    with zipfile.ZipFile(ipa) as archive:
        names = archive.namelist()
        plists = [n for n in names if re.fullmatch(r"Payload/[^/]+\.app/Info\.plist", n)]
        if len(plists) != 1:
            die(f"{ipa} holds {len(plists)} apps, expected one")
        app = plists[0].rsplit("/", 1)[0]
        # A signed build carries the profile of whoever signed it: their team and their devices.
        # Only the unsigned one, which SideStore signs on the device, is ever published
        if f"{app}/embedded.mobileprovision" in names or any(n.startswith(f"{app}/_CodeSignature/") for n in names):
            die(f"{ipa} is signed. Publish the unsigned one: tools/ios/build-ipa.sh ipa")
        info = plistlib.loads(archive.read(plists[0]))

    data = Path(ipa).read_bytes()
    privacy = {key: value for key, value in info.items() if re.fullmatch(r"NS\w+UsageDescription", key)}
    return {
        "bundleIdentifier": info["CFBundleIdentifier"],
        "version": info["CFBundleShortVersionString"],
        "buildVersion": str(info["CFBundleVersion"]),
        "minOSVersion": info.get("MinimumOSVersion"),
        "privacy": dict(sorted(privacy.items())),
        "size": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
    }


def changelog_entry(version):
    """The date and the lines of this version in site/CHANGELOG.md, as plain text."""
    text = (REPO / "site" / "CHANGELOG.md").read_text(encoding="utf-8")
    match = re.search(rf"^## \[{re.escape(version)}\] - (\d{{4}}-\d{{2}}-\d{{2}})\n(.*?)(?=^## \[|\Z)", text, re.S | re.M)
    if not match:
        return None, None
    lines = [re.sub(r"\*\*|`", "", line[2:].strip()) for line in match.group(2).splitlines() if line.startswith("- ")]
    return match.group(1), "\n".join(f"• {line}" for line in lines)


def project_bundle_id():
    """The identifier the project gives the app, before any local override."""
    config = (REPO / "iosApp" / "Configuration" / "Config.xcconfig").read_text(encoding="utf-8")
    match = re.search(r"^BUNDLE_ID\s*=\s*(\S+)", config, re.M)
    if not match:
        die("no BUNDLE_ID in iosApp/Configuration/Config.xcconfig")
    return match.group(1)


def version_key(version):
    return tuple(int(part) for part in re.findall(r"\d+", version))


def build_source(ipa_facts, previous, keep):
    version = ipa_facts["version"]
    date, notes = changelog_entry(version)
    entry = {
        "version": version,
        "buildVersion": ipa_facts["buildVersion"],
        "date": date or datetime.date.today().isoformat(),
        "localizedDescription": notes or f"Noteelus {version}",
        "downloadURL": f"{RELEASES}/v{version}/Noteelus-{version}-ios-unsigned.ipa",
        "size": ipa_facts["size"],
        "sha256": ipa_facts["sha256"],
    }
    if ipa_facts["minOSVersion"]:
        entry["minOSVersion"] = ipa_facts["minOSVersion"]

    # The versions already announced stay, each as it was published; this one replaces its own
    older = []
    for app in (previous or {}).get("apps", []):
        if app.get("bundleIdentifier") == ipa_facts["bundleIdentifier"]:
            older = [v for v in app.get("versions", []) if v.get("version") != version]
    versions = sorted([entry] + older, key=lambda v: version_key(v["version"]), reverse=True)[:keep]

    icon = f"{SITE}/assets/icon-256.png"
    return {
        "name": "Noteelus",
        "identifier": SOURCE_IDENTIFIER,
        "subtitle": "Notes in plain text, on your own devices",
        "description": DESCRIPTION,
        "iconURL": icon,
        "website": SITE,
        "apps": [
            {
                "name": "Noteelus",
                "bundleIdentifier": ipa_facts["bundleIdentifier"],
                "developerName": "Noteelus",
                "subtitle": "Notes in plain text, on your own devices",
                "localizedDescription": DESCRIPTION,
                "iconURL": icon,
                "versions": versions,
                # Everything the app asks the system for; it has no entitlement of its own
                "appPermissions": {"entitlements": [], "privacy": ipa_facts["privacy"]},
            }
        ],
        "news": [],
    }


def check(source, ipa_facts):
    """The rules SideStore applies when it reads a source and when it verifies a download."""
    problems = []
    if not source.get("name"):
        problems.append("the source has no name")
    for forbidden in ("marketplaceID",):
        if forbidden in json.dumps(source):
            problems.append(f"the source holds {forbidden}")
    for app in source["apps"]:
        for field in ("name", "bundleIdentifier", "developerName", "localizedDescription", "iconURL"):
            if not app.get(field):
                problems.append(f"the app has no {field}")
        if re.search(r"\.[A-Z0-9]{10}$", app.get("bundleIdentifier", "")):
            problems.append("the identifier ends with a team id: SideStore would add a second one")
        if "screenshots" in app:
            problems.append("screenshots: an iPad one without its size makes SideStore refuse the source")
        versions = app.get("versions", [])
        if not versions:
            problems.append("the app has no version")
        for v in versions:
            for field in ("version", "date", "downloadURL", "size"):
                if not v.get(field):
                    problems.append(f"version {v.get('version')} has no {field}")
            if not str(v.get("downloadURL", "")).startswith("https://"):
                problems.append(f"version {v.get('version')} is not downloaded over https")
            if not re.fullmatch(r"\d+(\.\d+){0,2}", str(v.get("version", ""))):
                problems.append(f"version {v.get('version')} is not a plain x.y.z: SideStore could not compare it")
        keys = [version_key(v["version"]) for v in versions if v.get("version")]
        if keys != sorted(keys, reverse=True) or len(set(keys)) != len(keys):
            problems.append("the versions are not newest first, each once")
        if versions and (versions[0]["version"], versions[0].get("sha256")) != (ipa_facts["version"], ipa_facts["sha256"]):
            problems.append(f"the .ipa ({ipa_facts['version']}) is older than a version already announced")
    return problems


def main():
    parser = argparse.ArgumentParser(description="Write the SideStore source of Noteelus from an unsigned .ipa")
    parser.add_argument("ipa", help="dist/Noteelus-<version>-ios-unsigned.ipa")
    parser.add_argument("--out", default=str(REPO / "dist" / "sidestore" / "source.json"),
                        help="where to write the source (default: dist/sidestore/source.json, which is not published)")
    parser.add_argument("--keep", type=int, default=5, help="how many versions the source goes on announcing")
    args = parser.parse_args()

    ipa = Path(args.ipa)
    if not ipa.is_file():
        die(f"no such file: {ipa}")
    facts = read_ipa(ipa)
    # A local BUNDLE_ID (docs/IOS_INSTALL.md gives one for an identifier Apple refuses) ends in the
    # .ipa: announced, it would be another app for everyone who installed the first
    if facts["bundleIdentifier"] != project_bundle_id():
        die(f"{ipa.name} is {facts['bundleIdentifier']}, not the project's {project_bundle_id()}: "
            "build it without a BUNDLE_ID in iosApp/Configuration/Local.xcconfig")
    expected = f"Noteelus-{facts['version']}-ios-unsigned.ipa"
    if ipa.name != expected:
        die(f"{ipa.name} holds version {facts['version']}: the release expects it to be named {expected}")

    out = Path(args.out)
    previous = json.loads(out.read_text(encoding="utf-8")) if out.is_file() else None
    announced = {app.get("bundleIdentifier") for app in (previous or {}).get("apps", [])}
    if announced and announced != {facts["bundleIdentifier"]}:
        die(f"{out} announces {', '.join(sorted(map(str, announced)))}: this .ipa is another app")
    source = build_source(facts, previous, max(1, args.keep))
    problems = check(source, facts)
    if problems:
        die("the source would be refused:\n  - " + "\n  - ".join(problems))

    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(source, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    newest = source["apps"][0]["versions"][0]
    print(out)
    print(f"Noteelus {newest['version']} ({newest['buildVersion']}), {newest['size']} bytes, sha256 {newest['sha256']}")
    print(f"It announces {newest['downloadURL']}")
    print("Publish that file in the release first, and the source only after it.")


if __name__ == "__main__":
    main()
