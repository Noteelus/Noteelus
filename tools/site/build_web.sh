#!/bin/bash
# Builds the production Compose Multiplatform WebAssembly bundle for Noteelus Anywhere
# and stages static files into site/anywhere/ (gitignored in the private repo, published to
# https://noteelus.github.io/anywhere/ via tools/site/sync_public_repo.sh).
#
# Prerequisites in local.properties (or env vars):
#   google.web.clientId=...   (or NOTEELUS_GOOGLE_WEB_CLIENT_ID)
#   google.web.apiKey=...     (or NOTEELUS_GOOGLE_WEB_API_KEY)
set -euo pipefail
cd "$(dirname "$0")/../.."

echo "Building Noteelus Anywhere (wasmJsBrowserDistribution)..."
./gradlew :composeApp:wasmJsBrowserDistribution --no-daemon

DIST_DIR="composeApp/build/dist/wasmJs/productionExecutable"
OUT_DIR="site/anywhere"

[ -d "$DIST_DIR" ] || { echo "Missing build output directory: $DIST_DIR"; exit 1; }

mkdir -p "$OUT_DIR"
rsync -a --delete "$DIST_DIR"/ "$OUT_DIR"/

echo ""
echo "Staged Noteelus Anywhere into $OUT_DIR:"
du -sh "$OUT_DIR"
ls -lh "$OUT_DIR" | head -n 25
if command -v gzip >/dev/null 2>&1; then
    total_gz=$(find "$OUT_DIR" -type f \( -name '*.wasm' -o -name '*.js' -o -name '*.mjs' -o -name '*.html' \) -exec sh -c 'gzip -c "$1" | wc -c' _ {} \; | awk '{s+=$1} END {printf "%.2f MB", s/1048576}')
    echo "Total gzipped code payload (.wasm/.js/.mjs/.html): $total_gz"
fi

if ! rg -q 'GOOGLE_WEB_CLIENT_ID = "[^"]+"' composeApp/build/generated/webConfig/kotlin/com/melanoxy/noteelus/data/drive/WebBuildConfig.kt 2>/dev/null; then
    echo ""
    echo "WARNING: GOOGLE_WEB_CLIENT_ID is empty in this build."
    echo "Add google.web.clientId=<client-id> and google.web.apiKey=<api-key> to local.properties before publishing."
fi
