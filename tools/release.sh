#!/bin/bash
# Builds the installers into dist/: the Mac .pkg and the Android .apk here, the Windows installer
# on GitHub's Windows machine (the app folder with Noteelus.exe can only be made on Windows), by
# NSIS from tools/installer/noteelus.nsi. Nothing is signed.
#
#   tools/release.sh              all three
#   tools/release.sh mac          only the .pkg
#   tools/release.sh android      only the .apk (debug key)
#   tools/release.sh windows      only the installer, built from what is pushed on origin/main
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
    JAVA_HOME="$jdk" ./gradlew :composeApp:packagePkg
    cp "composeApp/build/compose/binaries/main/pkg/Noteelus-$version.pkg" "dist/Noteelus-$version-mac.pkg"
fi

if [ "$what" = all ] || [ "$what" = android ]; then
    ./gradlew :androidApp:assembleDebug
    cp androidApp/build/outputs/apk/debug/androidApp-debug.apk "dist/Noteelus-$version-android.apk"
fi

if [ "$what" = all ] || [ "$what" = windows ]; then
    if [ "$(git rev-parse HEAD)" != "$(git rev-parse origin/main)" ]; then
        echo "Warning: the Windows installer is built from origin/main, which is not what is checked out here"
    fi
    before=$(gh run list --workflow windows-installer.yml --limit 1 --json databaseId --jq '.[0].databaseId // 0')
    gh workflow run windows-installer.yml --ref main
    # The new run takes a few seconds to appear in the list
    run="$before"
    for _ in $(seq 1 30); do
        run=$(gh run list --workflow windows-installer.yml --limit 1 --json databaseId --jq '.[0].databaseId // 0')
        [ "$run" != "$before" ] && break
        sleep 2
    done
    [ "$run" != "$before" ] || { echo "The Windows build did not start"; exit 1; }
    gh run watch "$run" --exit-status --interval 30
    # What the run saw when it installed, started and uninstalled the app
    gh run view "$run" --log | grep -o "SMOKE: .*" | sort -u || true
    rm -f dist/Noteelus-*-windows.exe
    gh run download "$run" --name Noteelus-windows --dir dist
fi

ls -lh dist
