#!/bin/bash
# Builds the installers into dist/: the Mac .dmg and the Android .apk here, the Windows .msi on
# GitHub (jpackage only makes an .msi on Windows). Nothing is signed.
#
#   tools/release.sh              all three
#   tools/release.sh mac          only the .dmg
#   tools/release.sh android      only the .apk (debug key)
#   tools/release.sh windows      only the .msi, built from what is pushed on origin/main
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
    JAVA_HOME="$jdk" ./gradlew :composeApp:packageDmg
    cp "composeApp/build/compose/binaries/main/dmg/Noteelus-$version.dmg" "dist/Noteelus-$version-mac.dmg"
fi

if [ "$what" = all ] || [ "$what" = android ]; then
    ./gradlew :androidApp:assembleDebug
    cp androidApp/build/outputs/apk/debug/androidApp-debug.apk "dist/Noteelus-$version-android.apk"
fi

if [ "$what" = all ] || [ "$what" = windows ]; then
    if [ "$(git rev-parse HEAD)" != "$(git rev-parse origin/main)" ]; then
        echo "Warning: the .msi is built from origin/main, which is not what is checked out here"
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
    rm -rf dist/.msi && mkdir dist/.msi
    gh run download "$run" --name Noteelus-windows --dir dist/.msi
    mv dist/.msi/*.msi "dist/Noteelus-$version-windows.msi"
    rm -rf dist/.msi
fi

ls -lh dist
