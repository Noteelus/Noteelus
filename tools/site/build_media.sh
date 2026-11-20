#!/bin/bash
# Encodes captured Retina assets from build/showcase-raw/ into optimized web & GitHub README media in site/assets/.
set -euo pipefail
cd "$(dirname "$0")/../.."

RAW="build/showcase-raw"
ASSETS="site/assets"
CLIPS="$ASSETS/clips"
GIFS="$ASSETS/gifs"
FFMPEG="${FFMPEG:-/opt/homebrew/bin/ffmpeg}"

command -v "$FFMPEG" >/dev/null 2>&1 || { echo "ffmpeg not found at $FFMPEG"; exit 1; }
[ -d "$RAW" ] || { echo "Missing $RAW. Run: NOTEELUS_CAPTURE_SHOWCASE=1 ./gradlew :composeApp:desktopTest --tests com.melanoxy.noteelus.ShowcaseCaptureTest"; exit 1; }

mkdir -p "$ASSETS" "$CLIPS" "$GIFS"

# 1. Brand icons & OG social card
python3 tools/site/build_icons.py "$ASSETS"
cp "$RAW/og.png" "$ASSETS/og.png"

# 2. Hero & studio stills (transparent RGBA PNG for hero window + backdrop-composited JPGs)
"$FFMPEG" -y -loglevel error -i "$RAW/hero-window.png" -vf "scale=1600:-2:flags=lanczos" "$ASSETS/hero-window.png"
"$FFMPEG" -y -loglevel error -i "$RAW/hero-window.png" -vf "scale=2400:-2:flags=lanczos" "$ASSETS/hero-window@2x.png"
"$FFMPEG" -y -loglevel error -i "$RAW/readme-hero.png" -vf "scale=1600:-2:flags=lanczos" -q:v 2 "$ASSETS/readme-hero.jpg"

encode_still() {
    local name="$1"
    local bg="$2"
    local width="$3"
    local src="$RAW/$name.png"
    [ -f "$src" ] || { echo "Missing $src"; exit 1; }
    if [ -n "$bg" ]; then
        "$FFMPEG" -y -loglevel error -i "$src" \
            -vf "scale=${width}:-2:flags=lanczos,split[a][b];[a]drawbox=x=0:y=0:w=iw:h=ih:color=${bg}:t=fill[bg];[bg][b]overlay=0:0" \
            -q:v 2 "$ASSETS/$name.jpg"
    else
        "$FFMPEG" -y -loglevel error -i "$src" -vf "scale=${width}:-2:flags=lanczos" -q:v 2 "$ASSETS/$name.jpg"
    fi
}

encode_still "comp-map-3d" "0xEBF0F7" 1400
encode_still "comp-map-2d" "0x151A21" 1400
encode_still "comp-vault" "0x151A21" 1400
encode_still "comp-files-gallery" "0xEEF2F7" 1400
encode_still "comp-themes" "" 1400
encode_still "comp-mobile" "" 840

# 3. Looping MP4 clips + posters for website + compact GIFs for GitHub README
encode_sequence() {
    local slug="$1"
    local poster_frame="$2"
    local fps="${3:-12}"
    local frame_dir="$RAW/frames/$slug"
    local palette
    palette="$(mktemp -t palette).png"

    # Web H.264 MP4 (1600px wide, yuv420p, faststart, muted)
    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
        -vf "scale=1600:-2:flags=lanczos,pad=ceil(iw/2)*2:ceil(ih/2)*2" \
        -c:v libx264 -pix_fmt yuv420p -movflags +faststart -crf 24 -an \
        "$CLIPS/$slug.mp4"

    # Representative poster JPG
    "$FFMPEG" -y -loglevel error -i "$frame_dir/frame_${poster_frame}.png" \
        -vf "scale=1600:-2:flags=lanczos" -q:v 3 \
        "$CLIPS/$slug.jpg"

    # Compact two-pass GIF (900px wide, 12fps) for GitHub README
    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
        -vf "fps=$fps,scale=900:-1:flags=lanczos,palettegen=stats_mode=diff" "$palette"
    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" -i "$palette" \
        -lavfi "fps=$fps,scale=900:-1:flags=lanczos[x];[x][1:v]paletteuse=dither=bayer:bayer_scale=3" \
        "$GIFS/$slug.gif"
    rm -f "$palette"
}

encode_sequence "spaces" "018" 12
encode_sequence "split" "014" 12
encode_sequence "maps" "024" 12

# Also provide friendly alias split-live.* as referenced in site & README
mv "$CLIPS/split.mp4" "$CLIPS/split-live.mp4"
mv "$CLIPS/split.jpg" "$CLIPS/split-live.jpg"
mv "$GIFS/split.gif" "$GIFS/split-live.gif"

echo "=== Encoded assets summary ==="
ls -lh "$ASSETS"/*.jpg "$ASSETS"/*.png "$CLIPS"/* "$GIFS"/*
