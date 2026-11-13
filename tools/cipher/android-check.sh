#!/bin/bash
# Runs the container cipher on an Android emulator's own providers, without installing the app:
# the cipher's classes as the desktop build compiled them (the Android file of its primitives is the
# same code, a test says so), with tools/cipher/AndroidCheck.java, as a dex run by app_process.
# The emulator is started read-only on its own port and stopped at the end; a real device is never
# used. Prints one line per check and ends with the check's exit code.
#
#   ./gradlew :composeApp:compileKotlinDesktop --max-workers=3
#   tools/cipher/android-check.sh Small_Phone_API_35 [port]       (emulator -list-avds names them)
set -euo pipefail
cd "$(dirname "$0")/../.."
avd="${1:?the name of an emulator}"
port="${2:-5586}"
serial="emulator-$port"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
adb="$sdk/platform-tools/adb"
classes=composeApp/build/classes/kotlin/desktop/main
[ -d "$classes/com/melanoxy/noteelus/data/cipher" ] || { echo "Compile the desktop target first"; exit 1; }
jar_of() { find "$HOME/.gradle/caches/modules-2" -name "$1" | sort | tail -1; }
stdlib=$(jar_of 'kotlin-stdlib-[0-9]*.jar')
json=$(jar_of 'kotlinx-serialization-json-jvm-*.jar')
core=$(jar_of 'kotlinx-serialization-core-jvm-*.jar')
d8=$(ls -d "$sdk"/build-tools/*/ | sort -V | tail -1)d8
platform=$(ls -d "$sdk"/platforms/android-*/ | sort -V | tail -1)android.jar

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/classes/com/melanoxy/noteelus/data/lock" "$work/dex"
cp -R "$classes/com/melanoxy/noteelus/data/cipher" "$work/classes/com/melanoxy/noteelus/data/"
cp "$classes"/com/melanoxy/noteelus/data/lock/LockHash*.class "$work/classes/com/melanoxy/noteelus/data/lock/"
javac -nowarn -source 8 -target 8 -cp "$work/classes:$stdlib" -d "$work/classes" tools/cipher/AndroidCheck.java 2> /dev/null
(cd "$work/classes" && jar cf ../app.jar .)
"$d8" --min-api 24 --lib "$platform" --output "$work/dex" "$work/app.jar" "$stdlib" "$json" "$core" > "$work/d8.log" 2>&1 || { cat "$work/d8.log"; exit 1; }
(cd "$work/dex" && zip -q ../check.zip classes*.dex)

"$sdk/emulator/emulator" -avd "$avd" -port "$port" -read-only -no-snapshot -no-window -no-audio -no-boot-anim > "$work/emulator.log" 2>&1 &
"$adb" -s "$serial" wait-for-device
until [ "$("$adb" -s "$serial" shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
echo "Android $("$adb" -s "$serial" shell getprop ro.build.version.release | tr -d '\r'), API $("$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')"
"$adb" -s "$serial" push "$work/check.zip" /data/local/tmp/noteelus-cipher-check.zip > /dev/null
status=0
"$adb" -s "$serial" shell "CLASSPATH=/data/local/tmp/noteelus-cipher-check.zip app_process /data/local/tmp AndroidCheck" || status=$?
"$adb" -s "$serial" shell rm /data/local/tmp/noteelus-cipher-check.zip
"$adb" -s "$serial" emu kill > /dev/null
wait
exit "$status"
