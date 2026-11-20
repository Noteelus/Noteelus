#!/bin/bash
# Builds the installers into dist/, all three on the Mac: the .pkg, the Android .apk and the
# Windows installer (tools/installer/build-windows.sh). The Mac app is signed with this Mac's own
# identity (tools/signing/sign-mac.sh), not Apple's; nothing else is signed.
#
#   tools/release.sh              all three
#   tools/release.sh mac          only the .pkg, once the shrunk app has passed its self-test: for Apple
#                                 silicon, or for Intel Macs with NOTEELUS_JDK=<an Intel JDK 21> (needs Rosetta)
#   tools/release.sh android      only the .apk (shrunk, signed with the debug key)
#   tools/release.sh windows      only the Windows installer
#
# The .apk is built first, whatever is asked for: the desktop app carries it to hand to a phone
# (composeApp's phoneApkResource), so a desktop installer made before it would say it has none.
#
# Always bump the app version before each new build so installers and installed copies cannot be
# confused: packageVersion in composeApp/build.gradle.kts, versionCode/versionName in
# androidApp/build.gradle.kts, getAppVersion() in AppVersion.{desktop,android,ios}.kt, and
# CFBundleShortVersionString/CFBundleVersion in iosApp/iosApp/Info.plist.
set -euo pipefail
cd "$(dirname "$0")/.."

what="${1:-all}"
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

if [ "$what" = all ] || [ "$what" = mac ]; then
    [ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
    # The shrunk app checks itself first: one whose self-test fails is not packaged
    tools/self-test.sh
    JAVA_HOME="$jdk" ./gradlew -Dorg.gradle.java.home="$jdk" :composeApp:packageReleasePkg
    # Gradle's .pkg holds an app it signed ad hoc. The same installer is put together again
    # around the app signed with the local identity (tools/signing/sign-mac.sh), with Gradle's
    # own scripts, pictures and settings: jpackage would sign ad hoc again
    app=composeApp/build/compose/binaries/main-release/app/Noteelus.app
    cp composeApp/icons/Assets.car "$app/Contents/Resources/Assets.car"
    /usr/libexec/PlistBuddy -c "Add :CFBundleIconName string Noteelus" "$app/Contents/Info.plist" 2>/dev/null \
        || /usr/libexec/PlistBuddy -c "Set :CFBundleIconName Noteelus" "$app/Contents/Info.plist"
    tools/signing/sign-mac.sh "$app"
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
    pkgbuild --root "$work/root" --component-plist "$work/component.plist" --install-location /Applications \
        --scripts "$work/gradle/Noteelus-app.pkg/Scripts" --identifier com.melanoxy.noteelus --version "$version" \
        "$work/parts/Noteelus-app.pkg" >/dev/null
    # One installer per kind of Mac: the Java runtime inside is built for one processor
    if file "$jdk/bin/java" | grep -q x86_64; then mac=mac-intel; else mac=mac-apple-silicon; fi
    # The installer's window shows the app's icon, not Java's mascot that jpackage puts there
    cp tools/installer/mac-installer-background.png "$work/gradle/Resources/Noteelus-background.png"
    cp tools/installer/mac-installer-background.png "$work/gradle/Resources/Noteelus-background-darkAqua.png"
    productbuild --distribution "$work/gradle/Distribution" --resources "$work/gradle/Resources" \
        --package-path "$work/parts" "dist/Noteelus-$version-$mac.pkg" >/dev/null
    rm -rf "$work"
fi

if [ "$what" = all ] || [ "$what" = windows ]; then
    tools/installer/build-windows.sh "dist/Noteelus-$version-windows.exe"
fi

ls -lh dist
