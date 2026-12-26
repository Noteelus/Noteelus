#!/bin/bash
# Encodes captured Light & Dark Retina screenshots from build/guide-raw/ into optimized JPGs in site/assets/guide/.
set -euo pipefail
cd "$(dirname "$0")/../.."

RAW="build/guide-raw"
OUT="site/assets/guide"
FFMPEG="${FFMPEG:-/opt/homebrew/bin/ffmpeg}"

command -v "$FFMPEG" >/dev/null 2>&1 || { echo "ffmpeg not found at $FFMPEG"; exit 1; }
[ -d "$RAW" ] || { echo "Missing $RAW. Run: NOTEELUS_CAPTURE_GUIDE=1 ./gradlew :composeApp:desktopTest --tests com.melanoxy.noteelus.app.GuideCaptureTest"; exit 1; }

mkdir -p "$OUT"

for src in "$RAW"/*.png; do
    [ -f "$src" ] || continue
    base="$(basename "${src%.png}")"
    case "$base" in
        guide-agenda|guide-agenda-dark|guide-whiteboard|guide-whiteboard-dark|guide-library|guide-library-dark) width=1600 ;;
        *) width=1400 ;;
    esac
    "$FFMPEG" -y -loglevel error -i "$src" -vf "scale=${width}:-2:flags=lanczos" -q:v 2 "$OUT/$base.jpg"
done

# AVIF variants (full + 800 px) served first via <picture>; the JPGs stay as fallback
"$(tools/site/pillow_python.sh)" tools/site/optimize_images.py scan "$OUT"

echo "=== Encoded guide assets ==="
ls -lh "$OUT"/*.jpg "$OUT"/*.avif
