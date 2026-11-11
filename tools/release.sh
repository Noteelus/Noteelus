#!/bin/bash
# Builds the installers into dist/, all three on the Mac: the .pkg, the Android .apk and the
# Windows installer (tools/installer/build-windows.sh). Nothing is signed.
#
#   tools/release.sh              all three
#   tools/release.sh mac          only the .pkg
#   tools/release.sh android      only the .apk (shrunk, signed with the debug key)
#   tools/release.sh windows      only the Windows installer
set -euo pipefail
cd "$(dirname "$0")/.."

what="${1:-all}"
version=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
mkdir -p dist

# Packaging refuses Homebrew's JDK, so a JDK 21 of another vendor is picked
jdk=""
for home in "$HOME"/Library/Java/JavaVirtualMachines/corretto-21*/Contents/Home \
            "/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
    if [ -x "$home/bin/jpackage" ]; then jdk="$home"; break; fi
done

if [ "$what" = all ] || [ "$what" = mac ]; then
    [ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
    JAVA_HOME="$jdk" ./gradlew :composeApp:packageReleasePkg
    cp "composeApp/build/compose/binaries/main-release/pkg/Noteelus-$version.pkg" "dist/Noteelus-$version-mac.pkg"
fi

if [ "$what" = all ] || [ "$what" = android ]; then
    ./gradlew :androidApp:assembleRelease
    cp androidApp/build/outputs/apk/release/androidApp-release.apk "dist/Noteelus-$version-android.apk"
fi

if [ "$what" = all ] || [ "$what" = windows ]; then
    tools/installer/build-windows.sh "dist/Noteelus-$version-windows.exe"
fi

ls -lh dist
