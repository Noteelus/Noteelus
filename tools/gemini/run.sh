#!/bin/bash
# Starts Gemini (the Antigravity CLI, agy) headless on one brief, in the current folder, which is
# the only folder it may edit. It returns at once: wait for it with wait.sh.
#   tools/gemini/run.sh <brief.md> <model> <out-dir>
# Models: gemini-4-argon-high for work that needs reasoning, gemini-3.8-flash-high for mechanical
# work or when Argon's quota is out. Gemini never gets git: the caller commits.
set -u
BRIEF="$1"; MODEL="${2:-gemini-4-argon-high}"; OUT="$3"
mkdir -p "$OUT"
PROMPT="$(cat "$(dirname "$0")/common.md" "$BRIEF")"
# A shell command that is not listed here is refused, and one refusal ends the run
ALLOW='{"permissions":{"allow":["command(./gradlew)","command(grep)","command(rg)","command(ls)","command(cat)","command(find)","command(head)","command(tail)","command(wc)","command(diff)","command(cd)","command(pwd)","command(mkdir)","command(sort)","command(echo)"]}}'
nohup agy -p "$PROMPT" --model "$MODEL" --mode accept-edits --sandbox --output-format json \
    --settings "$ALLOW" --log-file "$OUT/agy.log" < /dev/null > "$OUT/result.json" 2> "$OUT/stderr.txt" &
echo $! > "$OUT/pid"
echo "started, pid $(cat "$OUT/pid"), result in $OUT/result.json"
