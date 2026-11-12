# The JDK 21 that Compose's packaging runs on: it refuses Homebrew's JDK, so a JDK 21 of another
# vendor is picked. Sourced by tools/release.sh and tools/self-test.sh; sets $jdk, empty when none
jdk=""
# NOTEELUS_JDK names another JDK 21 home: an Intel one, run through Rosetta, builds the Intel app
if [ -n "${NOTEELUS_JDK:-}" ] && [ -x "$NOTEELUS_JDK/bin/jpackage" ]; then jdk="$NOTEELUS_JDK"; fi
# Corretto 21.0.6 first: it is the release tools/installer/build-windows.sh needs, so that the Mac and
# the Windows app run the same Java
for home in "$HOME"/Library/Java/JavaVirtualMachines/corretto-21.0.6/Contents/Home \
            "$HOME"/Library/Java/JavaVirtualMachines/corretto-21*/Contents/Home \
            "/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
    if [ -z "$jdk" ] && [ -x "$home/bin/jpackage" ]; then jdk="$home"; break; fi
done
