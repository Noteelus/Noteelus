#!/bin/bash
# Builds the Mac app as the .pkg ships it (shrunk by ProGuard, with its small Java runtime), then
# runs its perf run (Noteelus --perf-run) several times: the real window opens on demo notes of a
# temporary folder for about two minutes, plays a scripted session and closes. The owner's notes,
# his Drive and his keychain are never reached. Prints the median of the runs.
#
#   tools/perf-run.sh [folder] [runs] [groups]     the reports go to build/perf by default, 3 runs
#   tools/perf-run.sh build/perf 1 explorer         one run of the explorer's steps alone (20 s)
#   NOTEELUS_PERF_NO_BUILD=1 tools/perf-run.sh ...      runs the app built last, without building
#   NOTEELUS_GRADLE_ARGS="--max-workers=3" tools/perf-run.sh ...      more arguments for Gradle, none by default
set -euo pipefail
cd "$(dirname "$0")/.."

folder="${1:-build/perf}"
runs="${2:-3}"
only="${3:-}"
app=composeApp/build/compose/binaries/main-release/app/Noteelus.app

if [ -z "${NOTEELUS_PERF_NO_BUILD:-}" ]; then
    source tools/jdk21.sh
    [ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
    # As tools/self-test.sh: a Java runtime built for the other processor is made again
    runtime=composeApp/build/compose/tmp/main/runtime
    processor=$(file -b "$jdk/bin/java" | grep -o 'x86_64\|arm64' | head -1)
    if [ -f "$runtime/lib/libjli.dylib" ] && ! file -b "$runtime/lib/libjli.dylib" | grep -q "$processor"; then
        rm -rf "$runtime"
    fi
    # NOTEELUS_GRADLE_ARGS is split on its spaces on purpose: "--max-workers=3 --offline" is two arguments
    # shellcheck disable=SC2086
    JAVA_HOME="$jdk" ./gradlew :composeApp:createReleaseDistributable ${NOTEELUS_GRADLE_ARGS:-}
    tools/signing/sign-mac.sh "$app"
fi

# Old reports must not join the median of the new ones
mkdir -p "$folder"
rm -f "$folder"/run-*.md "$folder"/run-*.tsv "$folder"/summary.md
status=0
for run in $(seq 1 "$runs"); do
    if [ -n "$only" ]; then echo "Perf run $run of $runs: a window opens for the steps $only"
    else echo "Perf run $run of $runs: a window opens for about two minutes"; fi
    if [ -n "$only" ]; then
        "$app/Contents/MacOS/Noteelus" --perf-run "$folder/run-$run.md" --only "$only" || status=$?
    else
        "$app/Contents/MacOS/Noteelus" --perf-run "$folder/run-$run.md" || status=$?
    fi
    [ -f "$folder/run-$run.md" ] || { echo "The app wrote no report (exit code $status)"; exit 1; }
done
cat "$folder/summary.md"
echo
echo "Each run in full, with where its long frames went: $folder/run-*.md"
exit "$status"
