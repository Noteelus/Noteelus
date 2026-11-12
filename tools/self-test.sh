#!/bin/bash
# Builds the Mac app as the .pkg ships it, shrunk by ProGuard with its small Java runtime, and runs
# its self-test (Noteelus --self-test): no window opens and the notes are never touched. Prints the
# report and ends with the app's exit code, 0 when every check passed.
#
#   tools/self-test.sh [report-file]      the report goes to $TMPDIR/noteelus-self-test.txt by default
set -euo pipefail
cd "$(dirname "$0")/.."

source tools/jdk21.sh
[ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
report="${1:-${TMPDIR:-/tmp}/noteelus-self-test.txt}"

JAVA_HOME="$jdk" ./gradlew :composeApp:createReleaseDistributable
# Signed as the installed app is, so that the Keychain knows every build as the same program
tools/signing/sign-mac.sh composeApp/build/compose/binaries/main-release/app/Noteelus.app

# The app prints each line as it goes, and writes it to the report. An old report must not pass
# for the new one when the app cannot even start
rm -f "$report"
status=0
composeApp/build/compose/binaries/main-release/app/Noteelus.app/Contents/MacOS/Noteelus --self-test "$report" || status=$?
[ -f "$report" ] || echo "The app wrote no report (exit code $status)"
exit "$status"
