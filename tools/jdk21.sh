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

# Resolves $intel_jdk to an x86_64 macOS JDK 21 home, downloading Corretto 21.0.6 x64 into
# tools/installer/cache if needed, and verifies Rosetta 2 is available.
ensure_intel_jdk() {
    local rel_home="tools/installer/cache/corretto-21.0.6-macos-x64/amazon-corretto-21.jdk/Contents/Home"
    local tgz_release="21.0.6.7.1"
    local tgz_sha256="d444621a84ce91a314ac54525a2efa410b660e03c26b9895e83da2f76e0c5db5"
    intel_jdk=""

    if [ -n "${NOTEELUS_INTEL_JDK:-}" ] && [ -x "$NOTEELUS_INTEL_JDK/bin/jpackage" ]; then
        intel_jdk="$NOTEELUS_INTEL_JDK"
    elif [ -x "$rel_home/bin/jpackage" ]; then
        intel_jdk="$rel_home"
    else
        local common_git_dir main_root
        common_git_dir="$(git rev-parse --git-common-dir 2>/dev/null || true)"
        if [ -n "$common_git_dir" ]; then
            main_root="$(cd "$common_git_dir/.." 2>/dev/null && pwd || true)"
            if [ -n "$main_root" ] && [ -x "$main_root/$rel_home/bin/jpackage" ]; then
                intel_jdk="$main_root/$rel_home"
            fi
        fi
    fi

    if [ -z "$intel_jdk" ]; then
        local cache_dir="tools/installer/cache"
        local extract_dir="$cache_dir/corretto-21.0.6-macos-x64"
        local tgz="$cache_dir/amazon-corretto-$tgz_release-macosx-x64.tar.gz"
        mkdir -p "$cache_dir"
        curl -fL --retry 2 -o "$tgz" \
            "https://corretto.aws/downloads/resources/$tgz_release/amazon-corretto-$tgz_release-macosx-x64.tar.gz"
        echo "$tgz_sha256  $tgz" | shasum -a 256 -c - || { rm -f "$tgz"; echo "The Intel macOS JDK is not the expected file"; exit 1; }
        rm -rf "$extract_dir"
        mkdir -p "$extract_dir"
        tar -xzf "$tgz" -C "$extract_dir"
        rm -f "$tgz"
        intel_jdk="$rel_home"
    fi

    [ -x "$intel_jdk/bin/jpackage" ] || { echo "Intel JDK 21 not found or invalid: $intel_jdk"; exit 1; }
    file -b "$intel_jdk/bin/java" | grep -q x86_64 || { echo "Expected an x86_64 JDK at $intel_jdk"; exit 1; }
    arch -x86_64 /usr/bin/true 2>/dev/null || {
        echo "Rosetta 2 is required to build the Intel Mac installer (run: softwareupdate --install-rosetta --agree-to-license)"
        exit 1
    }
}
