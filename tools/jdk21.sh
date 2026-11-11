# The JDK 21 that Compose's packaging runs on: it refuses Homebrew's JDK, so a JDK 21 of another
# vendor is picked. Sourced by tools/release.sh and tools/self-test.sh; sets $jdk, empty when none
jdk=""
for home in "$HOME"/Library/Java/JavaVirtualMachines/corretto-21*/Contents/Home \
            "/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
    if [ -x "$home/bin/jpackage" ]; then jdk="$home"; break; fi
done
