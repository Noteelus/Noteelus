#!/usr/bin/env bash
# Writes the shape of the build into a folder: what each module resolves as dependencies, and what
# build-shape.init.gradle lists. Run it on two states of the repository and compare the folders:
#
#   tools/modularize/build-shape.sh <folder> [repository root, this one by default]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mkdir -p "$1" && cd "$1" && pwd)"
cd "${2:-$here/../..}"
./gradlew -I "$here/build-shape.init.gradle" dumpBuildShape -PshapeDir="$out" --console=plain -q
for module in composeApp androidApp; do
    # The dependencies as resolved, without the lines that only say where Gradle is
    ./gradlew ":$module:dependencies" --console=plain -q | grep -v -e '^$' > "$out/$module.dependencies.txt"
done
ls "$out"
