#!/bin/bash
# Smoke-tests the built Linux x86_64 AppImage inside a clean Ubuntu 22.04 Docker container:
#   1. Noteelus --self-test (under Xvfb + software GL)
#   2. Noteelus --mcp stdio JSON-RPC initialize handshake
#
#   tools/installer/test-linux.sh [path/to/Noteelus-linux-x86_64.AppImage]
set -euo pipefail
cd "$(dirname "$0")/../.."

version=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
appimage="${1:-dist/Noteelus-$version-linux-x86_64.AppImage}"
[ -f "$appimage" ] || { echo "Missing AppImage: $appimage"; exit 1; }

if ! docker info >/dev/null 2>&1; then
    echo "Docker daemon is not running. Start Docker Desktop and re-run: tools/installer/test-linux.sh $appimage"
    exit 1
fi

image_tag="noteelus-linux-selftest:22.04-v2"
if ! docker image inspect "$image_tag" >/dev/null 2>&1; then
    docker build --platform linux/amd64 -t "$image_tag" - <<'DOCKERFILE'
FROM ubuntu:22.04
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates \
    xvfb \
    libxrender1 \
    libxtst6 \
    libxi6 \
    libxext6 \
    libxrandr2 \
    libxcursor1 \
    libxinerama1 \
    libx11-6 \
    libgl1 \
    libglu1-mesa \
    libegl1 \
    libfontconfig1 \
    fonts-dejavu-core \
    libgtk-3-0 \
    libasound2 \
    libasound2-plugins \
    pulseaudio \
    gstreamer1.0-libav \
    gstreamer1.0-plugins-base \
    gstreamer1.0-plugins-good \
    gstreamer1.0-plugins-bad \
    gstreamer1.0-pulseaudio \
    xdg-utils \
    libstdc++6 \
    libgomp1 \
    libglib2.0-0 \
    dbus \
    locales \
    && locale-gen C.UTF-8 \
    && rm -rf /var/lib/apt/lists/*
DOCKERFILE
fi

abs_appimage="$(cd "$(dirname "$appimage")" && pwd)/$(basename "$appimage")"

# Prepare runnable binary inside the container: Docker Desktop's Rosetta for Linux rejects ELF
# e_ident[EI_PAD] AppImage magic bytes ("AI\x02") with Exec format error, so copy & clear those
# 3 bytes ONLY inside the ephemeral container copy when needed (dist/ remains untouched).
PREP_SNIPPET='
BIN=/app/Noteelus.AppImage
if ! "$BIN" --appimage-version >/dev/null 2>&1; then
    cp "$BIN" /tmp/test.AppImage
    printf "\x00\x00\x00" | dd of=/tmp/test.AppImage bs=1 seek=8 count=3 conv=notrunc status=none
    chmod +x /tmp/test.AppImage
    BIN=/tmp/test.AppImage
fi
'

echo "=== 1. Running --self-test inside $image_tag ==="
docker run --rm --platform linux/amd64 \
    -v "$abs_appimage:/app/Noteelus.AppImage:ro" \
    -e LIBGL_ALWAYS_SOFTWARE=1 \
    -e APPIMAGE_EXTRACT_AND_RUN=1 \
    -e LC_ALL=C.UTF-8 \
    -e LANG=C.UTF-8 \
    "$image_tag" \
    bash -lc '
        set -euo pipefail
        '"$PREP_SNIPPET"'
        export HOME=/tmp/noteelus-home
        mkdir -p "$HOME/.config/pulse"
        pulseaudio --start --exit-idle-time=-1 --disallow-exit >/dev/null 2>&1 || true
        pactl load-module module-null-sink sink_name=noteelus_null >/dev/null 2>&1 || true
        pactl set-default-sink noteelus_null >/dev/null 2>&1 || true
        xvfb-run -a -s "-screen 0 1440x900x24" "$BIN" --appimage-extract-and-run --self-test /tmp/report.txt
        echo "--- report ---"
        cat /tmp/report.txt
    '

echo "=== 2. Running --mcp initialize handshake ==="
docker run --rm -i --platform linux/amd64 \
    -v "$abs_appimage:/app/Noteelus.AppImage:ro" \
    -e APPIMAGE_EXTRACT_AND_RUN=1 \
    -e LC_ALL=C.UTF-8 \
    -e LANG=C.UTF-8 \
    "$image_tag" \
    bash -lc '
        set -euo pipefail
        '"$PREP_SNIPPET"'
        out=$(printf "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2024-11-05\",\"capabilities\":{},\"clientInfo\":{\"name\":\"smoke\",\"version\":\"1\"}}}\n" \
            | "$BIN" --appimage-extract-and-run --mcp | head -n 1)
        echo "$out"
        echo "$out" | grep -q "protocolVersion"
        echo "$out" | grep -qi "noteelus"
    '

echo "=== 3. Checking AppImage update metadata and desktop entry ==="
docker run --rm --platform linux/amd64 \
    -v "$abs_appimage:/app/Noteelus.AppImage:ro" \
    -e APPIMAGE_EXTRACT_AND_RUN=1 \
    -e LC_ALL=C.UTF-8 \
    -e LANG=C.UTF-8 \
    -e EXPECTED_VERSION="$version" \
    "$image_tag" \
    bash -lc '
        set -euo pipefail
        '"$PREP_SNIPPET"'
        expected_upd="gh-releases-zsync|Noteelus|noteelus.github.io|latest|Noteelus-*-linux-x86_64.AppImage.zsync"
        actual_upd=$("$BIN" --appimage-updateinformation)
        echo "updateinformation: $actual_upd"
        [ "$actual_upd" = "$expected_upd" ]
        cd /tmp
        rm -rf squashfs-root
        "$BIN" --appimage-extract noteelus.desktop >/dev/null
        desktop=squashfs-root/noteelus.desktop
        cat "$desktop"
        grep -qx "X-AppImage-Homepage=https://noteelus.github.io/" "$desktop"
        grep -qx "X-AppImage-Name=Noteelus" "$desktop"
        grep -qx "X-AppImage-Version=${EXPECTED_VERSION}" "$desktop"
        grep -qx "X-AppImage-Arch=x86_64" "$desktop"
        grep -qx "X-AppImage-UpdateURL=https://github.com/Noteelus/noteelus.github.io" "$desktop"
        rm -rf squashfs-root
    '

if [ -f "${appimage}.zsync" ]; then
    echo "=== 4. Verifying ${appimage}.zsync ==="
    expected_url="$(basename "$appimage")"
    expected_sha1="$(shasum -a 1 "$appimage" | awk '{print $1}')"
    expected_sha256="$(shasum -a 256 "$appimage" | awk '{print $1}')"
    header=$(LC_ALL=C awk 'BEGIN{RS="\r?\n\r?\n"} {print; exit}' "${appimage}.zsync")
    printf '%s\n' "$header" | grep -q '^zsync:'
    printf '%s\n' "$header" | grep -qx "URL: ${expected_url}"
    if printf '%s\n' "$header" | grep -qix "SHA-1: ${expected_sha1}"; then
        echo ".zsync verified (URL=${expected_url}, SHA-1=${expected_sha1})"
    elif printf '%s\n' "$header" | grep -qix "File-Hash: SHA-256:${expected_sha256}"; then
        echo ".zsync verified (URL=${expected_url}, SHA-256=${expected_sha256})"
    else
        echo "Error: .zsync digest did not match $appimage"
        printf '%s\n' "$header"
        exit 1
    fi
fi

echo "Linux AppImage smoke tests PASSED."
