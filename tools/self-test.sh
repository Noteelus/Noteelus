#!/bin/bash
# Builds the Mac app as the .pkg ships it, shrunk by ProGuard with its small Java runtime, and runs
# its self-test (Noteelus --self-test): no window opens and the notes are never touched. Prints the
# report and ends with the app's exit code, 0 when every check passed.
#
#   tools/self-test.sh [report-file]      the report goes to $TMPDIR/noteelus-self-test.txt by default
#   NOTEELUS_GRADLE_ARGS="--max-workers=3" tools/self-test.sh      more arguments for Gradle, none by default
set -euo pipefail
cd "$(dirname "$0")/.."

# In a git worktree (e.g. .claude/worktrees/<name>), local.properties is gitignored and lives at
# the main repository root: copy it in automatically so no worktree build ever ships without
# google.desktop.clientSecret or sdk.dir.
if [ ! -f local.properties ]; then
    common_git_dir="$(git rev-parse --git-common-dir 2>/dev/null || true)"
    if [ -n "$common_git_dir" ]; then
        main_root="$(cd "$common_git_dir/.." 2>/dev/null && pwd || true)"
        if [ -n "$main_root" ] && [ -f "$main_root/local.properties" ]; then
            cp "$main_root/local.properties" local.properties
        fi
    fi
fi

source tools/jdk21.sh
[ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
report="${1:-${TMPDIR:-/tmp}/noteelus-self-test.txt}"

# Gradle does not see that the JDK is for another processor (an Intel one after an Apple silicon
# one, or back): it would keep the Java runtime it built last, which the new launcher cannot load
runtime=composeApp/build/compose/tmp/main/runtime
processor=$(file -b "$jdk/bin/java" | grep -o 'x86_64\|arm64' | head -1)
if [ -f "$runtime/lib/libjli.dylib" ] && ! file -b "$runtime/lib/libjli.dylib" | grep -q "$processor"; then
    rm -rf "$runtime"
fi
for skiko_dylib in composeApp/build/compose/tmp/skiko/libskiko-*.dylib; do
    if [ -f "$skiko_dylib" ] && ! file -b "$skiko_dylib" | grep -q "$processor"; then
        rm -rf composeApp/build/compose/tmp/skiko
    fi
    break
done
app_launcher=composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/MacOS/Noteelus
if [ -f "$app_launcher" ] && ! file -b "$app_launcher" | grep -q "$processor"; then
    rm -rf composeApp/build/compose/binaries/main-release/app/Noteelus.app
fi

# The app carries the Android one of its own version to hand to a phone, built first: a Gradle call
# for both would assemble the Mac app before the .apk is there. The one of another version, left in
# the build folder by an earlier build, is never carried
version="$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)"
apk_folder=androidApp/build/outputs/apk/release
if ! grep -qs "\"versionName\": *\"$version\"" "$apk_folder/output-metadata.json"; then
    echo "Building the Android app $version, which the Mac app carries"
    # shellcheck disable=SC2086
    ./gradlew :androidApp:assembleRelease ${NOTEELUS_GRADLE_ARGS:-} \
        || echo "The Android app did not build: this Mac app carries none, its guide « Installer sur mon téléphone » says so"
fi

# NOTEELUS_GRADLE_ARGS is split on its spaces on purpose: "--max-workers=3 --offline" is two arguments
# shellcheck disable=SC2086
JAVA_HOME="$jdk" ./gradlew -Dorg.gradle.java.home="$jdk" :composeApp:createReleaseDistributable ${NOTEELUS_GRADLE_ARGS:-}
# Signed as the installed app is, so that the Keychain knows every build as the same program
tools/signing/sign-mac.sh composeApp/build/compose/binaries/main-release/app/Noteelus.app

# The app prints each line as it goes, and writes it to the report. An old report must not pass
# for the new one when the app cannot even start
rm -f "$report"
status=0
composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/MacOS/Noteelus --self-test "$report" || status=$?
[ -f "$report" ] || echo "The app wrote no report (exit code $status)"
exit "$status"
