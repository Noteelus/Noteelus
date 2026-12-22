#!/bin/bash
# Builds the Windows installer on the Mac, with nothing from a Windows machine:
#   1. the app's jars, shrunk by ProGuard, and the Windows build of the drawing library (Gradle);
#   2. a Windows Java runtime holding only the modules of tools/installer/runtime-modules.txt,
#      linked here by jlink from the Windows JDK's modules;
#   3. Noteelus.exe: the launcher jpackage itself uses, taken out of the Windows JDK, with the
#      app's icon and name written into it (brand_exe.py);
#   4. the installer, made by NSIS from tools/installer/noteelus.nsi.
#
#   tools/installer/build-windows.sh [output.exe]
#
# The Windows JDK (192 MB, Amazon Corretto) is downloaded once into tools/installer/cache.
set -euo pipefail
cd "$(dirname "$0")/../.."

version=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
out="${1:-dist/Noteelus-$version-windows.exe}"
cache=tools/installer/cache
image=composeApp/build/windows/Noteelus

# jlink only links a runtime of its own version: the Mac's JDK and the Windows JDK are the same
# Corretto release. To move to another release, change the three lines together
jdk_release=21.0.6.7.1
jdk_sha256=d67abba221a54dbc29df3c0383bfaf0b8fc7128bf4f0e9898d42fc79610a098d
mac_jdk="$HOME/Library/Java/JavaVirtualMachines/corretto-21.0.6/Contents/Home"

jdk_zip="$cache/corretto-$jdk_release-windows-x64-jdk.zip"
win_jdk="$cache/jdk21.0.6_7"

grep -q "Corretto-$jdk_release" "$mac_jdk/release" 2>/dev/null || {
    echo "Corretto $jdk_release is needed on the Mac, in $mac_jdk"; exit 1; }

mkdir -p "$cache"
if [ ! -d "$win_jdk/jmods" ]; then
    [ -f "$jdk_zip" ] || curl -fL --retry 2 -o "$jdk_zip" \
        "https://corretto.aws/downloads/resources/$jdk_release/amazon-corretto-$jdk_release-windows-x64-jdk.zip"
    echo "$jdk_sha256  $jdk_zip" | shasum -a 256 -c - || { echo "The Windows JDK is not the expected file"; exit 1; }
    unzip -q -o "$jdk_zip" -d "$cache"
    rm -f "$jdk_zip"
fi

if [ "${NOTEELUS_SKIP_GRADLE_SYNC:-0}" != "1" ]; then
    JAVA_HOME="$mac_jdk" ./gradlew :composeApp:windowsAppJars :composeApp:windowsSkikoNatives
fi

# The Google sign-in's client secret reaches the jars from local.properties
# (google.desktop.clientSecret) or NOTEELUS_GOOGLE_DESKTOP_SECRET, never from git. Without it the
# Windows app says Drive is not set up: stop, unless that is wanted. Only whether it is there is
# said, never the secret
secret_source=composeApp/build/generated/driveSecret/kotlin/com/melanoxy/noteelus/data/drive/DriveBuildSecret.kt
[ -f "$secret_source" ] || { echo "The build wrote no $secret_source: whether Drive is set up cannot be told"; exit 1; }
if grep -q 'GOOGLE_DESKTOP_CLIENT_SECRET = ""' "$secret_source"; then
    if [ "${NOTEELUS_NO_DRIVE:-}" != 1 ]; then
        echo "No Google client secret reached this build: Drive would not be set up on Windows."
        echo "Put google.desktop.clientSecret in local.properties, or set NOTEELUS_NO_DRIVE=1 to build without Drive."
        exit 1
    fi
    echo "Building without Drive (NOTEELUS_NO_DRIVE=1)"
else
    echo "Drive: the client secret is in this build"
fi

rm -rf "$image"
mkdir -p "$image/app/resources"
cp composeApp/build/windows/jars/*.jar "$image/app/"
# The drawing library sits next to the jars, as in Compose's own packaging on Windows
cp composeApp/build/windows/natives/* "$image/app/"
apk="androidApp/build/outputs/apk/release/androidApp-release.apk"
if [ -f "$apk" ]; then
    mkdir -p "$image/app/resources/install"
    cp "$apk" "$image/app/resources/install/Noteelus.apk.bin"
fi

# The native libraries of other systems are taken out of the jars that carry one for each
for jar in "$image"/app/jna-5*.jar; do
    zip -q -d "$jar" 'com/sun/jna/aix-*' 'com/sun/jna/darwin-*' 'com/sun/jna/linux-*' 'com/sun/jna/sunos-*' \
        'com/sun/jna/*bsd-*' 'com/sun/jna/win32-x86/*' 'com/sun/jna/win32-aarch64/*' > /dev/null || true
done
for jar in "$image"/app/sqlite-bundled-jvm-*.jar; do
    zip -q -d "$jar" 'natives/linux_*' 'natives/osx_*' > /dev/null || true
done
for jar in "$image"/app/onnxruntime-*.jar; do
    [ -f "$jar" ] && zip -q -d "$jar" 'ai/onnxruntime/native/linux-*' 'ai/onnxruntime/native/osx-*' 'ai/onnxruntime/native/*/*.dSYM/*' > /dev/null || true
done
for jar in "$image"/app/zstd-jni-*.jar; do
    [ -f "$jar" ] && zip -q -d "$jar" 'aix/*' 'darwin/*' 'freebsd/*' 'linux/*' 'win/x86/*' 'win/aarch64/*' > /dev/null || true
done

# Rewrite unsigned JARs deterministically so unchanged dependencies stay byte-identical across builds.
python3 tools/installer/normalize_jars.py "$image/app"

# java.exe stays in the runtime: with it a start that fails can be run from a terminal to read
# the error (docs/WINDOWS-AGENT.md)
# The runtime is left uncompressed: the installer compresses it better than jlink would, and an
# uncompressed runtime starts faster. jdk.crypto.mscapi only exists on Windows: it lets Java use
# the certificates Windows trusts
modules=$(grep -v '^#' tools/installer/runtime-modules.txt | grep -v '^$' | paste -sd, -),jdk.crypto.mscapi
"$mac_jdk/bin/jlink" --module-path "$win_jdk/jmods" --add-modules "$modules" \
    --strip-debug --no-man-pages --no-header-files --output "$image/runtime"

# The launcher reads app\Noteelus.cfg and starts the Java runtime of the folder runtime
rm -rf "$cache/jpackage"
"$mac_jdk/bin/jmod" extract --dir "$cache/jpackage" "$win_jdk/jmods/jdk.jpackage.jmod"
# It is given the app's icon and name, which jpackage can only do on Windows
python3 tools/installer/brand_exe.py \
    "$cache/jpackage/classes/jdk/jpackage/internal/resources/jpackageapplauncherw.exe" \
    composeApp/icons/noteelus.ico "$image/Noteelus.exe" Noteelus "$version"
cp composeApp/icons/noteelus.ico "$image/Noteelus.ico"

{
    printf '[Application]\r\n'
    main_jar=$(basename "$image"/app/composeApp-desktop*.jar)
    printf 'app.classpath=$APPDIR\\%s\r\n' "$main_jar"
    for jar in "$image"/app/*.jar; do
        name=$(basename "$jar")
        [ "$name" = "$main_jar" ] || printf 'app.classpath=$APPDIR\\%s\r\n' "$name"
    done
    printf 'app.mainclass=com.melanoxy.noteelus.MainKt\r\n\r\n'
    printf '[JavaOptions]\r\n'
    printf 'java-options=-Djpackage.app-version=%s\r\n' "$version"
    printf 'java-options=-Dcompose.application.resources.dir=$APPDIR\\resources\r\n'
    printf 'java-options=-Dcompose.application.configure.swing.globals=true\r\n'
    printf 'java-options=-Dskiko.library.path=$APPDIR\r\n'
    # Keep AWT/Swing off legacy Direct3D 9 so it does not contend with Skiko on Windows GPUs
    printf 'java-options=-Dsun.java2d.d3d=false\r\n'
    # Larger Skia Ganesh GPU cache for HiDPI (4K/5K/6K) displays
    printf 'java-options=-Dskiko.gpu.resourceCacheLimit=256m\r\n'
    # As the Mac's (composeApp/build.gradle.kts): Skiko's System.gc() every 30 s, concurrent
    printf 'java-options=-XX:+ExplicitGCInvokesConcurrent\r\n'
} > "$image/app/Noteelus.cfg"

mkdir -p "$(dirname "$out")"
out_abs="$(cd "$(dirname "$out")" && pwd)/$(basename "$out")"
image_abs="$(cd "$image" && pwd)"
# The Mac's makensis stops with an error under any locale that is not UTF-8
LC_ALL=en_US.UTF-8 makensis -V2 "-DAPPDIR=$image_abs" "-DVERSION=$version" "-DOUTFILE=$out_abs" tools/installer/noteelus.nsi

ls -lh "$out"
