#!/bin/bash
# Starts Gemini (the Antigravity CLI, agy) headless on one brief, in the current folder, which is
# the only folder it may edit. It returns at once: wait for it with wait.sh.
#   tools/gemini/run.sh <brief.md> <model> <out-dir> [free]
# With "free" as the fourth word Gemini runs outside the CLI's sandbox, so that ./gradlew reaches its
# daemon and Gemini runs its own tests (the owner, 14 November: « gib more to gemini, more freedom »).
# The list of commands below still holds, and so do the rules of common.md: its folder only, no git,
# no Gradle file edited. The caller reads the diff for a file outside the brief's list.
# Models: gemini-4-hydrogen-xhigh for everyday work (the default), gemini-4-argon-high kept for work
# that deserves it, gemini-3.8-flash-high for something quick. Gemini never gets git: the caller commits.
set -u
BRIEF="$1"; MODEL="${2:-gemini-4-hydrogen-xhigh}"; OUT="$3"
SANDBOX="--sandbox"; [ "${4:-}" = "free" ] && SANDBOX=""
mkdir -p "$OUT"
PROMPT="$(cat "$(dirname "$0")/common.md" "$BRIEF")"
# A shell command that is not listed here is refused, and one refusal ends the run
ALLOW='{"permissions":{"allow":["command(./gradlew)","command(grep)","command(rg)","command(ls)","command(cat)","command(find)","command(head)","command(tail)","command(wc)","command(diff)","command(cd)","command(pwd)","command(mkdir)","command(sort)","command(echo)"]}}'
nohup agy -p "$PROMPT" --model "$MODEL" --mode accept-edits $SANDBOX --output-format json \
    --settings "$ALLOW" --log-file "$OUT/agy.log" < /dev/null > "$OUT/result.json" 2> "$OUT/stderr.txt" &
echo $! > "$OUT/pid"
echo "started, pid $(cat "$OUT/pid"), result in $OUT/result.json"
