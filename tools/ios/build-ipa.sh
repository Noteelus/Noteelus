#!/bin/bash
# Builds and installs the iOS app without a paid Apple account (docs/IOS_INSTALL.md). Never touches
# /Applications or the Mac app.
#
#   tools/ios/build-ipa.sh sim [simulator name]   Debug build, installed and launched in the Simulator
#   tools/ios/build-ipa.sh device [--fast]      installed on the connected iPad or iPhone, signed with
#                                                 the free Personal Team (DEVICE=<name or id> picks one;
#                                                 --fast builds incremental Debug for rapid iteration)
#   tools/ios/build-ipa.sh ipa                    unsigned .ipa in dist/, for SideStore or AltStore
set -euo pipefail
cd "$(dirname "$0")/../.."

usage() {
    echo "Usage: tools/ios/build-ipa.sh sim [simulator name]"
    echo "       tools/ios/build-ipa.sh device [--fast]  (DEVICE=<name or id> when several are connected)"
    echo "       tools/ios/build-ipa.sh ipa"
}

die() {
    echo "$*" >&2
    exit 1
}

mode="${1:-}"
sim_name=""
device_config="Release"
case "$mode" in
    sim)
        [ "$#" -le 2 ] || { usage; echo "Quote a simulator name that has spaces."; exit 1; }
        sim_name="${2:-}"
        ;;
    device)
        if [ "$#" -eq 2 ] && [ "$2" = "--fast" ]; then
            device_config="Debug"
        elif [ "$#" -ne 1 ]; then
            usage
            exit 1
        fi
        ;;
    ipa) [ "$#" -eq 1 ] || { usage; exit 1; } ;;
    *) usage; exit 1 ;;
esac

[ "$(uname -s)" = Darwin ] || die "Building the iOS app needs a Mac."
xcodebuild -version >/dev/null 2>&1 || die "Xcode is missing or not selected. Install it from the App Store, open it once, then run:
  sudo xcode-select -s /Applications/Xcode.app/Contents/Developer"

# Xcode's script phase runs Gradle, which takes the JDK from JAVA_HOME. A JDK 21 wins over the one
# the shell exports, which may be older; JAVA_HOME only serves when none is found
# shellcheck source=/dev/null
source tools/jdk21.sh
[ -n "$jdk" ] || jdk="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
[ -n "$jdk" ] || jdk="${JAVA_HOME:-}"
[ -n "$jdk" ] || die "No JDK 21 found (Corretto 21 or Android Studio's). Install one or set JAVA_HOME."
export JAVA_HOME="$jdk"

local_config=iosApp/Configuration/Local.xcconfig
# .noindex: Spotlight never lists the iOS app bundles built here beside the Mac app
ios_build="$PWD/build/ios.noindex"
derived="$ios_build/DerivedData"
work=""
trap '[ -z "$work" ] || rm -rf "$work"' EXIT
mkdir -p "$ios_build"
work="$(mktemp -d "$ios_build/tmp.XXXXXX")"

run_xcodebuild() {
    local args=(-project iosApp/iosApp.xcodeproj -scheme iosApp "$@")
    if command -v xcbeautify >/dev/null 2>&1; then
        xcodebuild "${args[@]}" | xcbeautify
    else
        xcodebuild "${args[@]}"
    fi
}

bundle_id_of() {
    /usr/libexec/PlistBuddy -c "Print :CFBundleIdentifier" "$1/Info.plist"
}

# One "udid|state|name" line per usable simulator
list_simulators() {
    xcrun simctl list devices available \
        | sed -nE 's/^ +(.+) \(([0-9A-F-]{36})\) \((Booted|Shutdown)\) *$/\2|\3|\1/p'
}

build_sim() {
    local all found udid name app bundle_id
    all="$(list_simulators)"
    if [ -n "$sim_name" ]; then
        found="$(printf '%s\n' "$all" | WANTED="$sim_name" awk -F'|' '$3 == ENVIRON["WANTED"] || $1 == ENVIRON["WANTED"]')"
        [ -n "$found" ] || die "No simulator called \"$sim_name\". See: xcrun simctl list devices available"
    else
        found="$(printf '%s\n' "$all" | awk -F'|' '$3 ~ /^iPad/')"
        [ -n "$found" ] || die "No iPad simulator. Add one in Xcode > Window > Devices and Simulators."
    fi
    # A booted one first, else the first of the list
    found="$(printf '%s\n' "$found" | awk -F'|' '$2 == "Booted" { print; done = 1; exit } NR == 1 { first = $0 } END { if (!done) print first }')"
    udid="${found%%|*}"
    name="${found##*|}"

    app="$derived/Build/Products/Debug-iphonesimulator/Noteelus.app"
    rm -rf "$app"
    # arm64 only: the Kotlin framework has no Intel simulator target
    run_xcodebuild -configuration Debug -sdk iphonesimulator -destination "platform=iOS Simulator,id=$udid" \
        -derivedDataPath "$derived" ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
    [ -d "$app" ] || die "The build ended without $app"
    bundle_id="$(bundle_id_of "$app")"

    xcrun simctl bootstatus "$udid" -b >/dev/null
    open -a Simulator || true
    xcrun simctl install "$udid" "$app"
    xcrun simctl launch "$udid" "$bundle_id" >/dev/null
    echo "Noteelus is installed and running on the simulator \"$name\"."
}

config_team_id() {
    [ -f "$local_config" ] || return 0
    sed -nE 's/^[[:space:]]*TEAM_ID[[:space:]]*=[[:space:]]*([A-Za-z0-9]+).*/\1/p' "$local_config" | tail -n 1
}

# Sets $team. The id is never printed, and only ever written to Local.xcconfig. TEAM_ID given on the
# command line replaces the one in the file, so that a wrong first one can be corrected
read_team_id() {
    local saved updated="$work/Local.xcconfig"
    saved="$(config_team_id)"
    team="${TEAM_ID:-$saved}"
    if [ -n "${TEAM_ID:-}" ] && [ "$TEAM_ID" != "$saved" ]; then
        printf '%s' "$TEAM_ID" | grep -qE '^[A-Z0-9]{10}$' || die "TEAM_ID must be 10 capital letters and digits."
        : > "$updated"
        # The other lines (BUNDLE_ID) stay. grep fails when none is left
        if [ -f "$local_config" ]; then
            grep -vE '^[[:space:]]*TEAM_ID[[:space:]]*=' "$local_config" > "$updated" || true
        fi
        printf 'TEAM_ID=%s\n' "$TEAM_ID" >> "$updated"
        cp "$updated" "$local_config"
        echo "Wrote your team id to $local_config (git ignores this file)."
    fi
    [ -z "$team" ] || return 0
    cat >&2 <<'HELP'
No team id yet. Once:
  1. Xcode > Settings > Accounts: add your Apple ID, then Manage Certificates > + > Apple Development.
  2. The team id is the OU= field (10 characters) of that certificate:
       security find-certificate -c "Apple Development" -p | openssl x509 -noout -subject
     (the code in brackets shown by "security find-identity -v -p codesigning" can be another one)
  3. TEAM_ID=<that id> tools/ios/build-ipa.sh device      (writes it for the next times)
HELP
    exit 1
}

# Sets $device_udid and $device_name from the iPads and iPhones that devicectl can reach
find_device() {
    local json="$work/devices.json" found
    xcrun devicectl list devices --json-output "$json" >/dev/null
    found="$(python3 -I - "$json" "${DEVICE:-}" <<'PY'
import json, sys

# Exact paths only: a search at any depth meets the deprecation notices and the OS build "name" first.
# The paths under "properties" come first, the older ones are about to go
def read(device, *paths):
    for path in paths:
        node = device
        for key in path.split("."):
            node = node.get(key) if isinstance(node, dict) else None
        if node not in (None, ""):
            return node
    return None

with open(sys.argv[1]) as f:
    devices = json.load(f).get("result", {}).get("devices", [])
wanted = sys.argv[2]
for device in devices:
    # devicectl lists the simulators too
    if (read(device, "properties.hardware.fidelity", "hardwareProperties.reality") == "simulated"
            or device.get("visibilityClass") == "simulators"):
        continue
    family = read(device, "properties.hardware.productFamily", "hardwareProperties.productFamily")
    state = read(device, "connectionProperties.tunnelState", "properties.connection.state")
    if family not in ("iPad", "iPhone") or state == "unavailable":
        continue
    udid = read(device, "properties.hardware.udid", "hardwareProperties.udid", "identifier")
    name = read(device, "properties.state.name", "deviceProperties.name") or udid
    name = str(name).replace("\t", " ").replace("\n", " ")
    if udid and (not wanted or wanted in (udid, name, device.get("identifier"))):
        print(udid + "\t" + name)
PY
)"
    if [ -z "$found" ]; then
        die "No iPad or iPhone found${DEVICE:+ matching \"$DEVICE\"}. Plug it in, unlock it, tap \"Trust\", then check:
  xcrun devicectl list devices"
    fi
    if [ "$(printf '%s\n' "$found" | wc -l)" -gt 1 ]; then
        echo "Several devices. Run again with DEVICE=<name or id>:" >&2
        printf '%s\n' "$found" | awk -F'\t' '{ print "  " $2 "  (" $1 ")" }' >&2
        exit 1
    fi
    device_udid="${found%%$'\t'*}"
    device_name="${found#*$'\t'}"
}

first_time_help() {
    echo "The first time, on the device:"
    echo "  - Settings > Privacy & Security > Developer Mode: on, then restart (iOS and iPadOS 16 or later)"
    echo "  - Settings > General > VPN & Device Management: trust your developer account"
}

build_device() {
    local app bundle_id
    read_team_id
    find_device
    app="$derived/Build/Products/${device_config}-iphoneos/Noteelus.app"
    rm -rf "$app"
    echo "Building ($device_config) for \"$device_name\" (the first build takes a long time)"
    # Xcode's log repeats the team id: it is masked. pipefail keeps xcodebuild's failure
    if ! run_xcodebuild -configuration "$device_config" -destination "platform=iOS,id=$device_udid" \
        -derivedDataPath "$derived" -allowProvisioningUpdates -allowProvisioningDeviceRegistration \
        DEBUG_INFORMATION_FORMAT=dwarf build 2>&1 | sed -l "s/$team/<team id>/g"; then
        first_time_help
        die "The build failed. docs/IOS_INSTALL.md lists the usual signing errors."
    fi
    [ -d "$app" ] || die "The build ended without $app"
    bundle_id="$(bundle_id_of "$app")"

    if ! xcrun devicectl device install app --device "$device_udid" "$app"; then
        first_time_help
        die "The install failed."
    fi
    echo "Noteelus is installed on \"$device_name\". This install stops opening after 7 days: run this again to renew it."
    xcrun devicectl device process launch --device "$device_udid" "$bundle_id" \
        || echo "It did not launch from here (locked device, or developer not trusted yet)."
    first_time_help
}

build_ipa() {
    local version app ipa
    version="$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)"
    [ -n "$version" ] || die "No packageVersion found in composeApp/build.gradle.kts"
    ipa="dist/Noteelus-$version-ios-unsigned.ipa"
    # Its own DerivedData: a signed build of "device" must never leak its profile into the .ipa
    app="$ios_build/DerivedData-ipa/Build/Products/Release-iphoneos/Noteelus.app"
    rm -rf "$app"
    run_xcodebuild -configuration Release -sdk iphoneos -destination "generic/platform=iOS" \
        -derivedDataPath "$ios_build/DerivedData-ipa" \
        CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" \
        DEBUG_INFORMATION_FORMAT=dwarf build
    [ -d "$app" ] || die "The build ended without $app"

    # Zipped inside the temporary folder, then moved: dist/ never holds a half-written file
    mkdir "$work/Payload"
    ditto "$app" "$work/Payload/Noteelus.app"
    (cd "$work" && zip -qry Noteelus.ipa Payload)
    mkdir -p dist
    mv -f "$work/Noteelus.ipa" "$ipa"
    echo "$PWD/$ipa"
    echo "It is not signed: SideStore or AltStore sign it with your Apple ID when they install it."
}

case "$mode" in
    sim) build_sim ;;
    device) build_device ;;
    ipa) build_ipa ;;
esac
