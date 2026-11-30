#!/bin/bash
# Builds the installers into dist/, all four on the Mac: both Mac .pkgs (Intel x86_64 and Apple
# silicon arm64), the Android .apk and the Windows installer (tools/installer/build-windows.sh).
# The Mac apps are signed with this Mac's own identity (tools/signing/sign-mac.sh), not Apple's;
# nothing else is signed.
#
#   tools/release.sh                      all four (android, mac-intel, mac-apple-silicon, windows)
#   tools/release.sh mac                  both Mac .pkgs (mac-intel then mac-apple-silicon), or just
#                                         the targeted .pkg when NOTEELUS_JDK is explicitly set
#   tools/release.sh mac-apple-silicon    only the Apple silicon .pkg (alias: mac-arm64)
#   tools/release.sh mac-intel            only the Intel .pkg (alias: mac-x64; needs Rosetta)
#   tools/release.sh android              only the .apk (shrunk, signed with the debug key)
#   tools/release.sh windows              only the Windows installer
#
# The .apk is built first, whatever is asked for: the desktop apps carry it to hand to a phone
# (composeApp's phoneApkResource), so a desktop installer made before it would say it has none.
# When building multiple targets, mac-intel runs before mac-apple-silicon and windows so the Gradle
# build folder ends up with native Apple silicon artifacts rather than macIntelSqliteNative.
#
# Always bump the app version before each new build so installers and installed copies cannot be
# confused: packageVersion in composeApp/build.gradle.kts, versionCode/versionName in
# androidApp/build.gradle.kts, getAppVersion() in AppVersion.{desktop,android,ios}.kt, and
# CFBundleShortVersionString/CFBundleVersion in iosApp/iosApp/Info.plist.
set -euo pipefail
cd "$(dirname "$0")/.."

what="${1:-all}"
case "$what" in
    all|mac|mac-apple-silicon|mac-arm64|mac-intel|mac-x64|android|windows) ;;
    *)
        echo "Usage: $0 [all|mac|mac-apple-silicon|mac-intel|android|windows]"
        exit 1
        ;;
esac

version=$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' composeApp/build.gradle.kts)
mkdir -p dist

source tools/jdk21.sh

# Before the desktop apps: they pick the .apk up from androidApp's build folder. For the Mac or
# Windows alone, an Android build that fails does not stop them: they are built without the .apk,
# never with an older one, and their guide says the Android app is missing
apk=androidApp/build/outputs/apk/release/androidApp-release.apk
if [ "$what" = all ] || [ "$what" = android ]; then
    ./gradlew :androidApp:assembleRelease
    cp "$apk" "dist/Noteelus-$version-android.apk"
elif ! ./gradlew :androidApp:assembleRelease; then
    rm -f "$apk"
    echo "The Android app did not build: this desktop app carries no .apk, its guide « Installer sur mon téléphone » says so"
fi

build_mac_pkg() {
    local target_jdk="$1"
    local expected_arch="$2"
    local suffix="$3"

    # The shrunk app checks itself first: one whose self-test fails is not packaged
    NOTEELUS_JDK="$target_jdk" tools/self-test.sh
    JAVA_HOME="$target_jdk" ./gradlew -Dorg.gradle.java.home="$target_jdk" :composeApp:packageReleasePkg
    # Gradle's .pkg holds an app it signed ad hoc. The same installer is put together again
    # around the app signed with the local identity (tools/signing/sign-mac.sh), with Gradle's
    # own scripts, pictures and settings: jpackage would sign ad hoc again
    local app=composeApp/build/compose/binaries/main-release/app/Noteelus.app
    cp composeApp/icons/Assets.car "$app/Contents/Resources/Assets.car"
    /usr/libexec/PlistBuddy -c "Add :CFBundleIconName string Noteelus" "$app/Contents/Info.plist" 2>/dev/null \
        || /usr/libexec/PlistBuddy -c "Set :CFBundleIconName Noteelus" "$app/Contents/Info.plist"
    tools/signing/sign-mac.sh "$app"

    file -b "$app/Contents/MacOS/Noteelus" | grep -q "$expected_arch" || {
        echo "Expected $expected_arch launcher in $app"; exit 1; }
    file -b "$app/Contents/runtime/Contents/Home/lib/libjli.dylib" | grep -q "$expected_arch" || {
        echo "Expected $expected_arch Java runtime in $app"; exit 1; }

    local work
    work=$(mktemp -d)
    pkgutil --expand-full "composeApp/build/compose/binaries/main-release/pkg/Noteelus-$version.pkg" "$work/gradle"
    mkdir "$work/root" "$work/parts"
    ditto "$app" "$work/root/Noteelus.app"
    pkgbuild --analyze --root "$work/root" "$work/component.plist" >/dev/null
    # Not relocatable, as Gradle's: the installer must not update another copy found on the disk
    /usr/libexec/PlistBuddy -c "Add :0:BundleIsRelocatable bool false" "$work/component.plist" 2>/dev/null \
        || /usr/libexec/PlistBuddy -c "Set :0:BundleIsRelocatable false" "$work/component.plist"
    # The same version installed again replaces the app: builds of one version differ while it is tested
    /usr/libexec/PlistBuddy -c "Set :0:BundleIsVersionChecked false" "$work/component.plist"
    rm -f "$work/gradle/Noteelus-app.pkg/Scripts"/._*
    cat > "$work/gradle/Noteelus-app.pkg/Scripts/postinstall" <<'POSTINSTALL'
#!/bin/sh
chmod +r "/Applications/Noteelus.app/Contents/app/"*.jar 2>/dev/null || true
chgrp -R admin "/Applications/Noteelus.app" 2>/dev/null || true
chmod -R g+w "/Applications/Noteelus.app" 2>/dev/null || true
exit 0
POSTINSTALL
    chmod +x "$work/gradle/Noteelus-app.pkg/Scripts/postinstall"
    pkgbuild --root "$work/root" --component-plist "$work/component.plist" --install-location /Applications \
        --scripts "$work/gradle/Noteelus-app.pkg/Scripts" --identifier com.melanoxy.noteelus --version "$version" \
        "$work/parts/Noteelus-app.pkg" >/dev/null
    # The installer's window shows the app's icon, not Java's mascot that jpackage puts there
    cp tools/installer/mac-installer-background.png "$work/gradle/Resources/Noteelus-background.png"
    cp tools/installer/mac-installer-background.png "$work/gradle/Resources/Noteelus-background-darkAqua.png"
    productbuild --distribution "$work/gradle/Distribution" --resources "$work/gradle/Resources" \
        --package-path "$work/parts" "dist/Noteelus-$version-$suffix.pkg" >/dev/null
    rm -rf "$work" "$app"
}

if [ "$what" = mac ] && [ -n "${NOTEELUS_JDK:-}" ]; then
    [ -n "$jdk" ] || { echo "NOTEELUS_JDK has no jpackage: $NOTEELUS_JDK"; exit 1; }
    if file -b "$jdk/bin/java" | grep -q x86_64; then
        build_mac_pkg "$jdk" x86_64 mac-intel
    else
        build_mac_pkg "$jdk" arm64 mac-apple-silicon
    fi
else
    if [ "$what" = all ] || [ "$what" = mac ] || [ "$what" = mac-intel ] || [ "$what" = mac-x64 ]; then
        ensure_intel_jdk
        build_mac_pkg "$intel_jdk" x86_64 mac-intel
    fi

    if [ "$what" = all ] || [ "$what" = mac ] || [ "$what" = mac-apple-silicon ] || [ "$what" = mac-arm64 ]; then
        [ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
        build_mac_pkg "$jdk" arm64 mac-apple-silicon
    fi
fi

if [ "$what" = all ] || [ "$what" = windows ]; then
    tools/installer/build-windows.sh "dist/Noteelus-$version-windows.exe"
fi

ls -lh dist
