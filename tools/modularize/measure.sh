#!/usr/bin/env bash
# Times four edit-and-compile loops on the desktop target and adds one row to
# docs/perf/build-times.md, so the split of composeApp into modules is judged on numbers.
#
#   tools/modularize/measure.sh "<label>"
#
# Each loop runs twice and the second pass is the one kept: the first only brings Gradle and the
# Kotlin daemon to the state a developer is in while working. The task names carry no project path,
# so the same command compiles "every module" before and after the split. The probe edits are
# undone when the script ends, however it ends.
set -euo pipefail
cd "$(dirname "$0")/../.."
label="${1:?usage: tools/modularize/measure.sh <label>}"
report=docs/perf/build-times.md

# The files are looked up by name: they change folder as the modules are cut out
screen=$(git ls-files '*/commonMain/*/AgendaScreen.kt' | head -1)
parser=$(git ls-files '*/commonMain/*/NoteeBlockParser.kt' | head -1)
test_file=$(git ls-files '*/desktopTest/*/NoteeBlockParserTest.kt' | head -1)
[ -n "$screen" ] && [ -n "$parser" ] && [ -n "$test_file" ] || { echo "A probe file is missing"; exit 1; }
test_module=":$(echo "${test_file%%/src/*}" | tr / :)"
test_class="$(sed -n 's/^package //p' "$test_file" | head -1).NoteeBlockParserTest"

restore() { git checkout -- "$screen" "$parser"; }
trap restore EXIT

log=$(mktemp)
now() { python3 -c 'import time; print(time.time())'; }
# Runs Gradle and prints the seconds it took; a failed build stops the script with its output
timed() {
    local start end
    start=$(now)
    if ! ./gradlew "$@" --console=plain -q >"$log" 2>&1; then cat "$log"; exit 1; fi
    end=$(now)
    python3 -c "print(round($end - $start, 1))"
}

echo "Bringing the desktop classes up to date..."
timed compileKotlinDesktop compileTestKotlinDesktop >/dev/null

echo "1/4 nothing changed"
timed compileKotlinDesktop >/dev/null
nothing=$(timed compileKotlinDesktop)

echo "2/4 the body of a private function of an agenda screen"
printf '\nprivate fun modularizeProbe(): Int = 1\n' >> "$screen"
timed compileKotlinDesktop >/dev/null
sed -i '' 's/modularizeProbe(): Int = 1/modularizeProbe(): Int = 2/' "$screen"
body=$(timed compileKotlinDesktop)
git checkout -- "$screen"

echo "3/4 a public function added to the Notee parser, tests compiled too"
printf '\nfun modularizeProbeApiOne(): Int = 1\n' >> "$parser"
timed compileKotlinDesktop compileTestKotlinDesktop >/dev/null
sed -i '' 's/modularizeProbeApiOne/modularizeProbeApiTwo/' "$parser"
api=$(timed compileKotlinDesktop compileTestKotlinDesktop)

echo "4/4 a body change in the parser, then one parser test"
sed -i '' 's/modularizeProbeApiTwo(): Int = 1/modularizeProbeApiTwo(): Int = 3/' "$parser"
timed "$test_module:desktopTest" --tests "$test_class" >/dev/null
sed -i '' 's/modularizeProbeApiTwo(): Int = 3/modularizeProbeApiTwo(): Int = 4/' "$parser"
one_test=$(timed "$test_module:desktopTest" --tests "$test_class")

if [ ! -f "$report" ]; then
    cat > "$report" <<'EOF'
# Build times of the desktop edit-and-compile loop

Written by `tools/modularize/measure.sh`, in seconds, second pass of each loop. The load is the
machine's one-minute load average when the row was written: other Gradle builds running at the same
time make a row slower, so compare rows taken under a similar load.

| When | Label | Modules | Load | Nothing changed | Private body, agenda screen | Public function, parser + tests | Parser edit + one test |
|---|---|---|---|---|---|---|---|
EOF
fi
modules=$(grep -c '^include(' settings.gradle.kts)
load=$(uptime | sed 's/.*load averages*: *//' | awk '{print $1}')
echo "| $(date '+%Y-%m-%d %H:%M') | $label | $modules | $load | $nothing | $body | $api | $one_test |" >> "$report"
tail -1 "$report"
