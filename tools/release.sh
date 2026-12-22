#!/bin/bash
# Builds the installers into dist/, all four on the Mac: both Mac .pkgs (Intel x86_64 and Apple
# silicon arm64), the Android .apk and the Windows installer (tools/installer/build-windows.sh).
# The Mac apps are signed with this Mac's own identity (tools/signing/sign-mac.sh), not Apple's;
# nothing else is signed.
#
#   tools/release.sh                      all five (android, mac-apple-silicon, mac-intel, windows, linux)
#   tools/release.sh mac                  both Mac .pkgs (mac-apple-silicon then mac-intel), or just
#                                         the targeted .pkg when NOTEELUS_JDK is explicitly set
#   tools/release.sh mac-apple-silicon    only the Apple silicon .pkg (alias: mac-arm64)
#   tools/release.sh mac-intel            only the Intel .pkg (alias: mac-x64; cross-packaged from
#                                         native arm64 Gradle/ProGuard outputs on Apple silicon,
#                                         requiring Rosetta 2 for jpackage & --self-test)
#   tools/release.sh android              only the .apk (shrunk, signed with the debug key)
#   tools/release.sh windows              only the Windows installer
#   tools/release.sh linux                only the Linux x86_64 AppImage (FUSE 3)
#
# The .apk is built first, whatever is asked for: the desktop apps carry it to hand to a phone
# (composeApp's phoneApkResource), so a desktop installer made before it would say it has none.
# When building multiple targets on Apple silicon, mac-apple-silicon runs first on the native arm64
# JDK so mac-intel and windows reuse the exact same compiled & ProGuard-shrunk jars without running
# Gradle/Kotlin/KSP/ProGuard under Rosetta 2.
#
# Always bump the app version before each new build so installers and installed copies cannot be
# confused: packageVersion in composeApp/build.gradle.kts, versionCode/versionName in
# androidApp/build.gradle.kts, getAppVersion() in AppVersion.{desktop,android,ios}.kt, and
# CFBundleShortVersionString/CFBundleVersion in iosApp/iosApp/Info.plist.
set -euo pipefail
cd "$(dirname "$0")/.."

what="${1:-all}"
case "$what" in
    all|mac|mac-apple-silicon|mac-arm64|mac-intel|mac-x64|android|windows|linux) ;;
    *)
        echo "Usage: $0 [all|mac|mac-apple-silicon|mac-intel|android|windows|linux]"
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
if [ "$what" = all ]; then
    [ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
    # One parallel Gradle invocation overlaps Android APK, Desktop Kotlin, fast ProGuard, and all
    # three cross-platform jar/native sync tasks inside a single warm daemon.
    JAVA_HOME="$jdk" ./gradlew -Dorg.gradle.java.home="$jdk" \
        :androidApp:assembleRelease \
        :composeApp:proguardReleaseJars \
        :composeApp:macIntelAppJars :composeApp:macIntelSkikoNatives \
        :composeApp:windowsAppJars :composeApp:windowsSkikoNatives \
        :composeApp:linuxAppJars :composeApp:linuxSkikoNatives
    cp "$apk" "dist/Noteelus-$version-android.apk"
elif [ "$what" = android ]; then
    ./gradlew :androidApp:assembleRelease
    cp "$apk" "dist/Noteelus-$version-android.apk"
elif ! ./gradlew :androidApp:assembleRelease; then
    rm -f "$apk"
    echo "The Android app did not build: this desktop app carries no .apk, its guide « Installer sur mon téléphone » says so"
fi

repackage_mac_pkg() {
    local app="$1"
    local raw_pkg="$2"
    local out_pkg="$3"

    local work
    work=$(mktemp -d)
    pkgutil --expand-full "$raw_pkg" "$work/gradle"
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
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "/Applications/Noteelus.app" 2>/dev/null || true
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
        --package-path "$work/parts" "$out_pkg" >/dev/null
    rm -rf "$work"
}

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
    local ort_drop="ai/onnxruntime/native/osx-x64/*"
    local zstd_drop="darwin/x86_64/*"
    if [ "$expected_arch" = "x86_64" ]; then
        ort_drop="ai/onnxruntime/native/osx-aarch64/*"
        zstd_drop="darwin/aarch64/*"
    fi
    for jar in "$app/Contents/app"/onnxruntime-*.jar; do
        [ -f "$jar" ] && zip -q -d "$jar" 'ai/onnxruntime/native/linux-*' 'ai/onnxruntime/native/win-*' "$ort_drop" 'ai/onnxruntime/native/*/*.dSYM/*' > /dev/null || true
    done
    for jar in "$app/Contents/app"/zstd-jni-*.jar; do
        [ -f "$jar" ] && zip -q -d "$jar" 'aix/*' 'freebsd/*' 'linux/*' 'win/*' "$zstd_drop" > /dev/null || true
    done
    python3 tools/installer/normalize_jars.py "$app/Contents/app"
    cp composeApp/icons/Assets.car "$app/Contents/Resources/Assets.car"
    /usr/libexec/PlistBuddy -c "Add :CFBundleIconName string Noteelus" "$app/Contents/Info.plist" 2>/dev/null \
        || /usr/libexec/PlistBuddy -c "Set :CFBundleIconName Noteelus" "$app/Contents/Info.plist"
    python3 tools/installer/patch_mac_info_plist.py "$app/Contents/Info.plist"
    tools/signing/sign-mac.sh "$app"

    file -b "$app/Contents/MacOS/Noteelus" | grep -q "$expected_arch" || {
        echo "Expected $expected_arch launcher in $app"; exit 1; }
    file -b "$app/Contents/runtime/Contents/Home/lib/libjli.dylib" | grep -q "$expected_arch" || {
        echo "Expected $expected_arch Java runtime in $app"; exit 1; }

    repackage_mac_pkg "$app" "composeApp/build/compose/binaries/main-release/pkg/Noteelus-$version.pkg" "dist/Noteelus-$version-$suffix.pkg"
    /System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -u "$app" >/dev/null 2>&1 || true
    rm -rf "$app"
}

build_mac_intel_pkg_cross() {
    local host_jdk="$1"
    local intel_jdk="$2"

    # Keep worktree builds aligned with tools/self-test.sh: local.properties holds Drive secrets.
    if [ ! -f local.properties ]; then
        local common_git_dir main_root
        common_git_dir="$(git rev-parse --git-common-dir 2>/dev/null || true)"
        if [ -n "$common_git_dir" ]; then
            main_root="$(cd "$common_git_dir/.." 2>/dev/null && pwd || true)"
            if [ -n "$main_root" ] && [ -f "$main_root/local.properties" ]; then
                cp "$main_root/local.properties" local.properties
            fi
        fi
    fi

    # Compile, KSP, and ProGuard run natively on Apple silicon; only x86_64 Skiko/JavaFX/SQLite are swapped in.
    if [ "${NOTEELUS_SKIP_GRADLE_SYNC:-0}" != "1" ]; then
        JAVA_HOME="$host_jdk" ./gradlew -Dorg.gradle.java.home="$host_jdk" :composeApp:macIntelAppJars :composeApp:macIntelSkikoNatives
    fi

    local work
    work=$(mktemp -d)
    (
        trap 'rm -rf "$work"' EXIT

        local modules jlink_bin host_ver intel_ver host_impl intel_impl
        modules=$(grep -v '^#' tools/installer/runtime-modules.txt | grep -v '^$' | paste -sd, -)
        host_ver=$(grep '^JAVA_VERSION=' "$host_jdk/release" 2>/dev/null || true)
        intel_ver=$(grep '^JAVA_VERSION=' "$intel_jdk/release" 2>/dev/null || true)
        host_impl=$(grep '^IMPLEMENTOR_VERSION=' "$host_jdk/release" 2>/dev/null || true)
        intel_impl=$(grep '^IMPLEMENTOR_VERSION=' "$intel_jdk/release" 2>/dev/null || true)
        if [ -n "$host_ver" ] && [ "$host_ver" = "$intel_ver" ] && [ "$host_impl" = "$intel_impl" ]; then
            jlink_bin="$host_jdk/bin/jlink"
        else
            jlink_bin="$intel_jdk/bin/jlink"
        fi
        "$jlink_bin" --module-path "$intel_jdk/jmods" --add-modules "$modules" \
            --strip-debug --no-man-pages --no-header-files --strip-native-commands \
            --output "$work/runtime"

        mkdir -p "$work/input"
        cp composeApp/build/mac-intel/jars/*.jar "$work/input/"
        for jar in "$work"/input/onnxruntime-*.jar; do
            [ -f "$jar" ] && zip -q -d "$jar" 'ai/onnxruntime/native/linux-*' 'ai/onnxruntime/native/win-*' 'ai/onnxruntime/native/osx-aarch64/*' 'ai/onnxruntime/native/*/*.dSYM/*' > /dev/null || true
        done
        for jar in "$work"/input/zstd-jni-*.jar; do
            [ -f "$jar" ] && zip -q -d "$jar" 'aix/*' 'freebsd/*' 'linux/*' 'win/*' 'darwin/aarch64/*' > /dev/null || true
        done
        python3 tools/installer/normalize_jars.py "$work/input"
        local main_jar
        main_jar=$(basename "$work"/input/composeApp-desktop*.jar)

        mkdir -p "$work/app-out"
        "$intel_jdk/bin/jpackage" --type app-image \
            --name Noteelus \
            --app-version "$version" \
            --mac-package-identifier com.melanoxy.noteelus \
            --icon composeApp/icons/noteelus.icns \
            --runtime-image "$work/runtime" \
            --input "$work/input" \
            --main-jar "$main_jar" \
            --main-class com.melanoxy.noteelus.MainKt \
            --dest "$work/app-out" \
            --java-options '-Dcompose.application.resources.dir=$APPDIR/resources' \
            --java-options '-Dcompose.application.configure.swing.globals=true' \
            --java-options '-XX:+ExplicitGCInvokesConcurrent' \
            --java-options '-Dskiko.library.path=$APPDIR' \
            --java-options '-Xdock:name=Noteelus'

        local app="$work/app-out/Noteelus.app"
        cp composeApp/build/mac-intel/natives/* "$app/Contents/app/"
        mkdir -p "$app/Contents/app/resources"
        if [ -f "$apk" ]; then
            mkdir -p "$app/Contents/app/resources/install"
            cp "$apk" "$app/Contents/app/resources/install/Noteelus.apk.bin"
        fi
        cp composeApp/icons/Assets.car "$app/Contents/Resources/Assets.car"
        /usr/libexec/PlistBuddy -c "Add :CFBundleIconName string Noteelus" "$app/Contents/Info.plist" 2>/dev/null \
            || /usr/libexec/PlistBuddy -c "Set :CFBundleIconName Noteelus" "$app/Contents/Info.plist"
        python3 tools/installer/patch_mac_info_plist.py "$app/Contents/Info.plist"

        cat > "$work/entitlements.plist" <<'ENTITLEMENTS'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>com.apple.security.cs.allow-jit</key>
    <true/>
    <key>com.apple.security.cs.allow-unsigned-executable-memory</key>
    <true/>
    <key>com.apple.security.cs.disable-library-validation</key>
    <true/>
</dict>
</plist>
ENTITLEMENTS
        codesign --force --deep --options runtime --entitlements "$work/entitlements.plist" --sign - "$app" 2>/dev/null
        tools/signing/sign-mac.sh "$app"

        file -b "$app/Contents/MacOS/Noteelus" | grep -q x86_64 || {
            echo "Expected x86_64 launcher in $app"; exit 1; }
        file -b "$app/Contents/runtime/Contents/Home/lib/libjli.dylib" | grep -q x86_64 || {
            echo "Expected x86_64 Java runtime in $app"; exit 1; }
        file -b "$app/Contents/app/libskiko-macos-x64.dylib" | grep -q x86_64 || {
            echo "Expected x86_64 Skiko native in $app"; exit 1; }

        local report="${TMPDIR:-/tmp}/noteelus-self-test-x64.txt"
        rm -f "$report"
        local status=0
        "$app/Contents/MacOS/Noteelus" --self-test "$report" || status=$?
        [ -f "$report" ] || echo "The app wrote no report (exit code $status)"
        [ "$status" -eq 0 ] || exit "$status"

        mkdir -p "$work/raw-pkg"
        "$intel_jdk/bin/jpackage" --type pkg \
            --app-image "$app" \
            --name Noteelus \
            --app-version "$version" \
            --mac-package-identifier com.melanoxy.noteelus \
            --dest "$work/raw-pkg"

        repackage_mac_pkg "$app" "$work/raw-pkg/Noteelus-$version.pkg" "dist/Noteelus-$version-mac-intel.pkg"
        /System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -u "$app" >/dev/null 2>&1 || true
    )
}

if [ "$what" = all ]; then
    ensure_intel_jdk
    # Run arm64 self-test first (fast because proguardReleaseJars is already UP-TO-DATE), then
    # package all four desktop installers concurrently.
    NOTEELUS_JDK="$jdk" tools/self-test.sh
    pkg_logs=$(mktemp -d)
    trap 'rm -rf "$pkg_logs"' EXIT

    (
        JAVA_HOME="$jdk" ./gradlew -Dorg.gradle.java.home="$jdk" :composeApp:packageReleasePkg
        app=composeApp/build/compose/binaries/main-release/app/Noteelus.app
        for jar in "$app/Contents/app"/onnxruntime-*.jar; do
            [ -f "$jar" ] && zip -q -d "$jar" 'ai/onnxruntime/native/linux-*' 'ai/onnxruntime/native/win-*' 'ai/onnxruntime/native/osx-x64/*' 'ai/onnxruntime/native/*/*.dSYM/*' > /dev/null || true
        done
        for jar in "$app/Contents/app"/zstd-jni-*.jar; do
            [ -f "$jar" ] && zip -q -d "$jar" 'aix/*' 'freebsd/*' 'linux/*' 'win/*' 'darwin/x86_64/*' > /dev/null || true
        done
        python3 tools/installer/normalize_jars.py "$app/Contents/app"
        cp composeApp/icons/Assets.car "$app/Contents/Resources/Assets.car"
        /usr/libexec/PlistBuddy -c "Add :CFBundleIconName string Noteelus" "$app/Contents/Info.plist" 2>/dev/null \
            || /usr/libexec/PlistBuddy -c "Set :CFBundleIconName Noteelus" "$app/Contents/Info.plist"
        python3 tools/installer/patch_mac_info_plist.py "$app/Contents/Info.plist"
        tools/signing/sign-mac.sh "$app"
        file -b "$app/Contents/MacOS/Noteelus" | grep -q arm64 || { echo "Expected arm64 launcher in $app"; exit 1; }
        file -b "$app/Contents/runtime/Contents/Home/lib/libjli.dylib" | grep -q arm64 || { echo "Expected arm64 Java runtime in $app"; exit 1; }
        repackage_mac_pkg "$app" "composeApp/build/compose/binaries/main-release/pkg/Noteelus-$version.pkg" "dist/Noteelus-$version-mac-apple-silicon.pkg"
        /System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -u "$app" >/dev/null 2>&1 || true
        rm -rf "$app"
    ) >"$pkg_logs/mac-arm64.log" 2>&1 &
    pid_arm=$!

    (
        if [ -n "$jdk" ] && file -b "$jdk/bin/java" | grep -q arm64; then
            NOTEELUS_SKIP_GRADLE_SYNC=1 build_mac_intel_pkg_cross "$jdk" "$intel_jdk"
        else
            build_mac_pkg "$intel_jdk" x86_64 mac-intel
        fi
    ) >"$pkg_logs/mac-x64.log" 2>&1 &
    pid_x64=$!

    NOTEELUS_SKIP_GRADLE_SYNC=1 tools/installer/build-windows.sh "dist/Noteelus-$version-windows.exe" >"$pkg_logs/windows.log" 2>&1 &
    pid_win=$!

    NOTEELUS_SKIP_GRADLE_SYNC=1 tools/installer/build-linux.sh "dist/Noteelus-$version-linux-x86_64.AppImage" >"$pkg_logs/linux.log" 2>&1 &
    pid_lin=$!

    pkg_fail=0
    for entry in "mac-apple-silicon:$pid_arm:$pkg_logs/mac-arm64.log" "mac-intel:$pid_x64:$pkg_logs/mac-x64.log" "windows:$pid_win:$pkg_logs/windows.log" "linux:$pid_lin:$pkg_logs/linux.log"; do
        name="${entry%%:*}"
        rest="${entry#*:}"
        pid="${rest%%:*}"
        logf="${rest#*:}"
        if wait "$pid"; then
            echo "=== [$name] OK ==="
            tail -n 5 "$logf"
        else
            echo "=== [$name] FAILED ==="
            cat "$logf"
            pkg_fail=1
        fi
    done
    rm -rf "$pkg_logs"
    trap - EXIT
    [ "$pkg_fail" -eq 0 ] || exit 1
elif [ "$what" = mac ] && [ -n "${NOTEELUS_JDK:-}" ]; then
    [ -n "$jdk" ] || { echo "NOTEELUS_JDK has no jpackage: $NOTEELUS_JDK"; exit 1; }
    if file -b "$jdk/bin/java" | grep -q x86_64; then
        build_mac_pkg "$jdk" x86_64 mac-intel
    else
        build_mac_pkg "$jdk" arm64 mac-apple-silicon
    fi
else
    if [ "$what" = mac ] || [ "$what" = mac-apple-silicon ] || [ "$what" = mac-arm64 ]; then
        [ -n "$jdk" ] || { echo "No JDK 21 with jpackage found (Corretto 21 or Android Studio's)"; exit 1; }
        build_mac_pkg "$jdk" arm64 mac-apple-silicon
    fi

    if [ "$what" = mac ] || [ "$what" = mac-intel ] || [ "$what" = mac-x64 ]; then
        ensure_intel_jdk
        if [ -n "$jdk" ] && file -b "$jdk/bin/java" | grep -q arm64; then
            build_mac_intel_pkg_cross "$jdk" "$intel_jdk"
        else
            build_mac_pkg "$intel_jdk" x86_64 mac-intel
        fi
    fi

    if [ "$what" = windows ]; then
        tools/installer/build-windows.sh "dist/Noteelus-$version-windows.exe"
    fi

    if [ "$what" = linux ]; then
        tools/installer/build-linux.sh "dist/Noteelus-$version-linux-x86_64.AppImage"
    fi
fi

case "$what" in
    all) delta_platforms="mac-apple-silicon,mac-intel,windows,linux-x64,android" ;;
    mac) delta_platforms="mac-apple-silicon,mac-intel" ;;
    mac-apple-silicon|mac-arm64) delta_platforms="mac-apple-silicon" ;;
    mac-intel|mac-x64) delta_platforms="mac-intel" ;;
    windows) delta_platforms="windows" ;;
    linux) delta_platforms="linux-x64" ;;
    android) delta_platforms="android" ;;
esac
python3 tools/installer/build_deltas.py --version "$version" --depth 3 --dist dist --platforms "$delta_platforms" \
    || echo "Warning: delta generation skipped/incomplete"

python3 tools/installer/prune_dist.py --keep-releases 4 || true

ls -lh dist
