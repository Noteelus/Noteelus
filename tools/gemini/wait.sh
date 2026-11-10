#!/bin/bash
# Waits up to 9 minutes for the run started by run.sh, and says DONE or RUNNING. Call it again
# while it says RUNNING: never go on before DONE.
#   tools/gemini/wait.sh <out-dir>
PID="$(cat "$1/pid")"
for _ in $(seq 1 54); do
    kill -0 "$PID" 2>/dev/null || { echo DONE; exit 0; }
    sleep 10
done
echo RUNNING
