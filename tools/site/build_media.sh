#!/bin/bash
# Encodes captured Light & Dark Retina assets from build/showcase-raw/ into optimized web & GitHub README media in site/assets/.
set -euo pipefail
cd "$(dirname "$0")/../.."

RAW="build/showcase-raw"
ASSETS="site/assets"
CLIPS="$ASSETS/clips"
GIFS="$ASSETS/gifs"
FFMPEG="${FFMPEG:-/opt/homebrew/bin/ffmpeg}"

command -v "$FFMPEG" >/dev/null 2>&1 || { echo "ffmpeg not found at $FFMPEG"; exit 1; }
PY="$(tools/site/pillow_python.sh)"
OPT="tools/site/optimize_images.py"
[ -d "$RAW" ] || { echo "Missing $RAW. Run: NOTEELUS_CAPTURE_SHOWCASE=1 ./gradlew :composeApp:desktopTest --tests com.melanoxy.noteelus.app.ShowcaseCaptureTest"; exit 1; }

mkdir -p "$ASSETS" "$CLIPS" "$GIFS"

# 1. Brand icons & OG social card
python3 tools/site/build_icons.py "$ASSETS"
cp "$RAW/og.png" "$ASSETS/og.png"

# 2. Hero (Simple mode Light + Dark RGBA PNGs) & studio README card
"$FFMPEG" -y -loglevel error -i "$RAW/hero-window.png" -vf "scale=1600:-2:flags=lanczos" "$ASSETS/hero-window.png"
"$FFMPEG" -y -loglevel error -i "$RAW/hero-window.png" -vf "scale=2400:-2:flags=lanczos" "$ASSETS/hero-window@2x.png"
"$FFMPEG" -y -loglevel error -i "$RAW/hero-window-dark.png" -vf "scale=1600:-2:flags=lanczos" "$ASSETS/hero-window-dark.png"
"$FFMPEG" -y -loglevel error -i "$RAW/hero-window-dark.png" -vf "scale=2400:-2:flags=lanczos" "$ASSETS/hero-window-dark@2x.png"
"$FFMPEG" -y -loglevel error -i "$RAW/readme-hero.png" -vf "scale=1600:-2:flags=lanczos" -q:v 2 "$ASSETS/readme-hero.jpg"
# AVIF variants (1600 + 800 px) served via <picture> on the comparison pages
"$PY" "$OPT" still "$RAW/hero-window.png" "$ASSETS/hero-window" --width 1600
"$PY" "$OPT" still "$RAW/hero-window-dark.png" "$ASSETS/hero-window-dark" --width 1600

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
    # AVIF variants (full + small width) served first via <picture>; the JPG stays as fallback
    "$PY" "$OPT" still "$src" "$ASSETS/$name" --width "$width"
}

# Flush Light stills (borderless edge-to-edge inside .frame, or studio cards with baked backdrop)
encode_still "comp-map-3d" "" 1400
encode_still "comp-map-2d" "" 1400
encode_still "comp-vault" "" 1400
encode_still "comp-files-gallery" "" 1400
encode_still "comp-themes" "" 1400
encode_still "comp-mobile" "" 840

# Flush Dark Ink stills
encode_still "comp-map-3d-dark" "" 1400
encode_still "comp-map-2d-dark" "" 1400
encode_still "comp-vault-dark" "" 1400
encode_still "comp-files-gallery-dark" "" 1400
encode_still "comp-themes-dark" "" 1400
encode_still "comp-mobile-dark" "" 840

# 3. Looping MP4 clips + posters for website (+ compact GIFs for GitHub README on Light)
encode_sequence() {
    local slug="$1"
    local poster_frame="$2"
    local fps="${3:-12}"
    local make_gif="${4:-false}"
    local frame_dir="$RAW/frames/$slug"
    local palette

    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
        -vf "scale='min(1440,iw)':-2:flags=lanczos,pad=ceil(iw/2)*2:ceil(ih/2)*2" \
        -c:v libvpx-vp9 -b:v 0 -crf 33 -row-mt 1 -deadline good -cpu-used 2 -pix_fmt yuv420p -an \
        "$CLIPS/$slug.webm"

    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
        -vf "scale='min(1440,iw)':-2:flags=lanczos,pad=ceil(iw/2)*2:ceil(ih/2)*2" \
        -c:v libx264 -preset slow -crf 26 -pix_fmt yuv420p -movflags +faststart -an \
        "$CLIPS/$slug.mp4"

    # 720 px variants picked by site.js on phones / narrow columns (~3x lighter)
    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
        -vf "scale=720:-2:flags=lanczos,pad=ceil(iw/2)*2:ceil(ih/2)*2" \
        -c:v libvpx-vp9 -b:v 0 -crf 33 -row-mt 1 -deadline good -cpu-used 2 -pix_fmt yuv420p -an \
        "$CLIPS/$slug-720.webm"

    "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
        -vf "scale=720:-2:flags=lanczos,pad=ceil(iw/2)*2:ceil(ih/2)*2" \
        -c:v libx264 -preset slow -crf 26 -pix_fmt yuv420p -movflags +faststart -an \
        "$CLIPS/$slug-720.mp4"

    "$FFMPEG" -y -loglevel error -i "$frame_dir/frame_${poster_frame}.png" \
        -vf "scale='min(1440,iw)':-2:flags=lanczos" -q:v 5 \
        "$CLIPS/$slug.jpg"

    # WebP posters (1440 + 720 px) + AVIF stills for split-live (1440 + 800 px) used by the site
    "$PY" "$OPT" poster "$frame_dir/frame_${poster_frame}.png" "$CLIPS/$slug"
    if [ "$slug" = "split" ] || [ "$slug" = "split-dark" ]; then
        "$PY" "$OPT" still "$frame_dir/frame_${poster_frame}.png" "$CLIPS/$slug" --width 1440
    fi

    if [ "$make_gif" = "true" ]; then
        palette="$(mktemp -t palette).png"
        "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" \
            -vf "fps=$fps,scale=900:-1:flags=lanczos,palettegen=stats_mode=diff" "$palette"
        "$FFMPEG" -y -loglevel error -framerate "$fps" -i "$frame_dir/frame_%03d.png" -i "$palette" \
            -lavfi "fps=$fps,scale=900:-1:flags=lanczos[x];[x][1:v]paletteuse=dither=bayer:bayer_scale=3" \
            "$GIFS/$slug.gif"
        rm -f "$palette"
    fi
}

encode_sequence "spaces" "004" 12 true
encode_sequence "spaces-dark" "004" 12 false
encode_sequence "split" "004" 12 true
encode_sequence "split-dark" "004" 12 false
encode_sequence "maps" "024" 12 true
encode_sequence "maps-dark" "024" 12 false

# Friendly aliases split-live.* as referenced in site & README
# (split.webm -> split-live.webm, split-dark-720.webp -> split-live-dark-720.webp, ...)
for f in "$CLIPS"/split.* "$CLIPS"/split-720.* "$CLIPS"/split-800.* "$CLIPS"/split-dark.* "$CLIPS"/split-dark-720.* "$CLIPS"/split-dark-800.*; do
    [ -f "$f" ] || continue
    base="$(basename "$f")"
    mv "$f" "$CLIPS/split-live${base#split}"
done
mv "$GIFS/split.gif" "$GIFS/split-live.gif"

echo "=== Encoded assets summary ==="
ls -lh "$ASSETS"/*.jpg "$ASSETS"/*.png "$CLIPS"/* "$GIFS"/*
