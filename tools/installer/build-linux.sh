#!/bin/bash
# Builds the Linux x86_64 AppImage (FUSE 3 type2-runtime) on macOS with nothing from a Linux host:
#   1. the app's jars shrunk by ProGuard, plus Linux x64 JavaFX and Skiko natives (Gradle);
#   2. a Linux x64 Java runtime holding only the modules in tools/installer/runtime-modules.txt,
#      linked via jlink from the cached Amazon Corretto Linux x64 JDK;
#   3. an AppDir with AppRun, .desktop, icon, metainfo, runtime, and app jars;
#   4. SquashFS payload appended to AppImage/type2-runtime (FUSE 3 + --appimage-extract-and-run).
#
#   tools/installer/build-linux.sh [output.AppImage]
#
# Prerequisites on macOS: brew install squashfs (for mksquashfs).
set -euo pipefail
cd "$(dirname "$0")/../.."

# Copy local.properties automatically when building inside a git worktree so Drive secret is present.
if [ ! -f local.properties ]; then
    common_git_dir="$(git rev-parse --git-common-dir 2>/dev/null || true)"
    if [ -n "$common_git_dir" ]; then
        main_root="$(cd "$common_git_dir/.." 2>/dev/null && pwd || true)"
        if [ -n "$main_root" ] && [ -f "$main_root/local.properties" ]; then
            cp "$main_root/local.properties" local.properties
        fi
    fi
fi

version=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
out="${1:-dist/Noteelus-$version-linux-x86_64.AppImage}"
cache=tools/installer/cache
work=composeApp/build/linux-x64
appdir="$work/Noteelus.AppDir"
squashfs="$work/Noteelus.squashfs"

# Keep Corretto release locked to the macOS JDK so cross-jlink links cleanly.
jdk_release=21.0.6.7.1
jdk_sha256=a935c870c56c3a6d9fad6411fa20e026471c9842f50dd84aa7b2fdda3edeb5f3
mac_jdk="$HOME/Library/Java/JavaVirtualMachines/corretto-21.0.6/Contents/Home"
linux_jdk_tar="$cache/amazon-corretto-$jdk_release-linux-x64.tar.gz"
linux_jdk="$cache/amazon-corretto-$jdk_release-linux-x64"

runtime_tag=20251108
runtime_sha256=2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d
runtime_bin="$cache/type2-runtime-$runtime_tag-x86_64"

mksquashfs_bin="$(command -v mksquashfs || true)"
if [ -z "$mksquashfs_bin" ] && [ -x /opt/homebrew/bin/mksquashfs ]; then
    mksquashfs_bin=/opt/homebrew/bin/mksquashfs
fi
if [ -z "$mksquashfs_bin" ]; then
    echo "mksquashfs is required to build the Linux AppImage. Install it with: brew install squashfs"
    exit 1
fi

zsyncmake_bin="$(command -v zsyncmake || true)"
if [ -z "$zsyncmake_bin" ] && [ -x /opt/homebrew/bin/zsyncmake ]; then
    zsyncmake_bin=/opt/homebrew/bin/zsyncmake
fi
if [ -z "$zsyncmake_bin" ]; then
    echo "zsyncmake is required to generate AppImage .zsync metadata. Install it with: brew install zsync"
    exit 1
fi

grep -q "Corretto-$jdk_release" "$mac_jdk/release" 2>/dev/null || {
    echo "Corretto $jdk_release is needed on the Mac, in $mac_jdk"; exit 1; }

mkdir -p "$cache"
if [ ! -d "$linux_jdk/jmods" ]; then
    if [ ! -f "$linux_jdk_tar" ]; then
        curl -fL --retry 2 -o "$linux_jdk_tar" \
            "https://corretto.aws/downloads/resources/$jdk_release/amazon-corretto-$jdk_release-linux-x64.tar.gz"
    fi
    echo "$jdk_sha256  $linux_jdk_tar" | shasum -a 256 -c - || {
        echo "The Linux JDK tarball does not match the expected SHA-256"; exit 1; }
    rm -rf "$linux_jdk"
    mkdir -p "$linux_jdk"
    tar -xzf "$linux_jdk_tar" -C "$linux_jdk" --strip-components=1
    rm -f "$linux_jdk_tar"
fi

if [ ! -f "$runtime_bin" ]; then
    curl -fL --retry 2 -o "$runtime_bin" \
        "https://github.com/AppImage/type2-runtime/releases/download/$runtime_tag/runtime-x86_64"
fi
echo "$runtime_sha256  $runtime_bin" | shasum -a 256 -c - || {
    echo "The AppImage runtime binary does not match the expected SHA-256"; exit 1; }

if [ "${NOTEELUS_SKIP_GRADLE_SYNC:-0}" != "1" ]; then
    JAVA_HOME="$mac_jdk" ./gradlew :composeApp:linuxAppJars :composeApp:linuxSkikoNatives
fi

# Verify Google Drive desktop client secret reached the compiled jars (never print the secret).
secret_source=composeApp/build/generated/driveSecret/kotlin/com/melanoxy/noteelus/data/drive/DriveBuildSecret.kt
[ -f "$secret_source" ] || { echo "The build wrote no $secret_source: whether Drive is set up cannot be told"; exit 1; }
if grep -q 'GOOGLE_DESKTOP_CLIENT_SECRET = ""' "$secret_source"; then
    if [ "${NOTEELUS_NO_DRIVE:-}" != 1 ]; then
        echo "No Google client secret reached this build: Drive would not be set up on Linux."
        echo "Put google.desktop.clientSecret in local.properties, or set NOTEELUS_NO_DRIVE=1 to build without Drive."
        exit 1
    fi
    echo "Building without Drive (NOTEELUS_NO_DRIVE=1)"
else
    echo "Drive: the client secret is in this build"
fi

rm -rf "$appdir" "$squashfs"
mkdir -p "$appdir/usr/lib/app/resources" "$appdir/usr/share/icons/hicolor/256x256/apps" "$appdir/usr/share/metainfo"

cp "$work/jars/"*.jar "$appdir/usr/lib/app/"
cp "$work/natives/"* "$appdir/usr/lib/app/"
apk="androidApp/build/outputs/apk/release/androidApp-release.apk"
if [ -f "$apk" ]; then
    mkdir -p "$appdir/usr/lib/app/resources/install"
    cp "$apk" "$appdir/usr/lib/app/resources/install/Noteelus.apk.bin"
fi

# Keep only linux-x64 native libraries inside multi-platform jars.
for jar in "$appdir/usr/lib/app/"jna-5*.jar; do
    [ -f "$jar" ] && zip -q -d "$jar" \
        'com/sun/jna/aix-*' 'com/sun/jna/darwin-*' 'com/sun/jna/sunos-*' \
        'com/sun/jna/*bsd-*' 'com/sun/jna/win32-*' \
        'com/sun/jna/linux-x86/*' 'com/sun/jna/linux-arm*' 'com/sun/jna/linux-aarch64/*' \
        'com/sun/jna/linux-ppc*' 'com/sun/jna/linux-mips*' 'com/sun/jna/linux-loongarch64/*' \
        'com/sun/jna/linux-s390x/*' 'com/sun/jna/linux-riscv64/*' > /dev/null || true
done
for jar in "$appdir/usr/lib/app/"sqlite-bundled-jvm-*.jar; do
    [ -f "$jar" ] && zip -q -d "$jar" 'natives/linux_arm64/*' 'natives/osx_*' 'natives/windows_*' > /dev/null || true
done
for jar in "$appdir/usr/lib/app/"onnxruntime-*.jar; do
    [ -f "$jar" ] && zip -q -d "$jar" \
        'ai/onnxruntime/native/linux-aarch64/*' \
        'ai/onnxruntime/native/osx-*' \
        'ai/onnxruntime/native/win-*' \
        'ai/onnxruntime/native/*/*.dSYM/*' > /dev/null || true
done
for jar in "$appdir/usr/lib/app/"zstd-jni-*.jar; do
    [ -f "$jar" ] && zip -q -d "$jar" \
        'aix/*' 'darwin/*' 'freebsd/*' 'win/*' \
        'linux/aarch64/*' 'linux/arm/*' 'linux/i386/*' 'linux/loongarch64/*' \
        'linux/mips64/*' 'linux/ppc64/*' 'linux/ppc64le/*' 'linux/riscv64/*' 'linux/s390x/*' > /dev/null || true
done

# Rewrite unsigned JARs deterministically so unchanged dependencies stay byte-identical across builds.
python3 tools/installer/normalize_jars.py "$appdir/usr/lib/app"

modules=$(grep -v '^#' tools/installer/runtime-modules.txt | grep -v '^$' | paste -sd, -)
"$mac_jdk/bin/jlink" --module-path "$linux_jdk/jmods" --add-modules "$modules" \
    --strip-debug --no-man-pages --no-header-files --output "$appdir/usr/lib/runtime"

# Ensure Linux launcher/JNI binaries are executable.
chmod -R a+rX "$appdir/usr/lib/runtime" "$appdir/usr/lib/app"
chmod +x "$appdir/usr/lib/runtime/bin/"*

# Icons
icon_src="site/assets/icon-256.png"
if [ ! -f "$icon_src" ]; then
    icon_src="composeApp/src/desktopMain/resources/noteelus-icon.png"
fi
cp "$icon_src" "$appdir/noteelus.png"
cp "$icon_src" "$appdir/.DirIcon"
cp "$icon_src" "$appdir/usr/share/icons/hicolor/256x256/apps/noteelus.png"

# Desktop entry
cat > "$appdir/noteelus.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Noteelus
Comment=Offline notebook with live math tables, charts, offline maps, and encrypted vaults
Exec=AppRun %F
Icon=noteelus
Categories=Office;Utility;
Terminal=false
StartupWMClass=com-melanoxy-noteelus-MainKt
MimeType=text/markdown;text/plain;application/pdf;application/vnd.comicbook+zip;application/vnd.comicbook-rar;application/x-cbz;application/x-cbr;application/x-cb7;application/x-cbt;
X-AppImage-Homepage=https://noteelus.github.io/
X-AppImage-Name=Noteelus
X-AppImage-Version=$version
X-AppImage-Arch=x86_64
X-AppImage-UpdateURL=https://github.com/Noteelus/noteelus.github.io
EOF

# AppStream metainfo
cat > "$appdir/usr/share/metainfo/com.melanoxy.noteelus.appdata.xml" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<component type="desktop-application">
  <id>com.melanoxy.noteelus</id>
  <name>Noteelus</name>
  <summary>Offline notebook with live math tables, charts, offline maps, and encrypted vaults</summary>
  <metadata_license>CC0-1.0</metadata_license>
  <launchable type="desktop-id">noteelus.desktop</launchable>
  <url type="homepage">https://noteelus.github.io/</url>
  <releases>
    <release version="$version" date="$(date -u +%Y-%m-%d)"/>
  </releases>
</component>
EOF

# AppRun launcher
cat > "$appdir/AppRun" <<EOF
#!/bin/sh
set -eu
HERE="\$(dirname "\$(readlink -f "\$0")")"
APP_DIR="\$HERE/usr/lib/app"
JAVA_BIN="\$HERE/usr/lib/runtime/bin/java"

CP=""
MAIN_JAR=""
for jar in "\$APP_DIR"/composeApp-desktop*.jar; do
    if [ -f "\$jar" ]; then
        MAIN_JAR="\$jar"
        CP="\$jar"
        break
    fi
done
for jar in "\$APP_DIR"/*.jar; do
    if [ "\$jar" = "\$MAIN_JAR" ]; then
        continue
    fi
    if [ -z "\$CP" ]; then
        CP="\$jar"
    else
        CP="\$CP:\$jar"
    fi
done

exec "\$JAVA_BIN" \\
    -Djpackage.app-version=$version \\
    -Dcompose.application.resources.dir="\$APP_DIR/resources" \\
    -Dcompose.application.configure.swing.globals=true \\
    -Dskiko.library.path="\$APP_DIR" \\
    -Dskiko.gpu.resourceCacheLimit=256m \\
    -XX:+ExplicitGCInvokesConcurrent \\
    -cp "\$CP" \\
    com.melanoxy.noteelus.MainKt \\
    "\$@"
EOF
chmod +x "$appdir/AppRun"

"$mksquashfs_bin" "$appdir" "$squashfs" -root-owned -noappend -repro-time 1577836800 -comp zstd -Xcompression-level 15 >/dev/null

mkdir -p "$(dirname "$out")"
cat "$runtime_bin" "$squashfs" > "$out"
chmod +x "$out"
rm -f "$squashfs"

update_info="gh-releases-zsync|Noteelus|noteelus.github.io|latest|Noteelus-*-linux-x86_64.AppImage.zsync"
python3 tools/installer/embed_appimage_update.py "$out" "$update_info"
"$zsyncmake_bin" -u "$(basename "$out")" -o "${out}.zsync" "$out"
python3 tools/installer/embed_appimage_update.py --ensure-zsync-sha1 "$out" "${out}.zsync"

ls -lh "$out" "${out}.zsync"
