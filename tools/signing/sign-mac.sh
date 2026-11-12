#!/bin/bash
# Signs a built Noteelus.app with this Mac's own signing identity, a self-signed certificate kept
# in ~/.noteelus/signing (made on first use, never in git, as Android's debug key is).
#
# Why: macOS ties what it grants an app (access to a folder, to the microphone) to who signed it.
# An unsigned app is another program at each build; signed with one certificate, every build has
# the same designated requirement. It was first meant to stop the Keychain asking at each update
# and did not: the Keychain wants Apple's team or the exact program, so the Mac's keys now live
# in a private file (MacFileNoteeKeyStore) and the Keychain is no longer read.
# This is not Apple's signature: Gatekeeper still says the developer is not identified.
#
#   tools/signing/sign-mac.sh path/to/Noteelus.app
set -euo pipefail
app="$1"
home="$HOME/.noteelus/signing"
keychain="$home/noteelus-signing.keychain-db"

if [ ! -f "$keychain" ]; then
    mkdir -p "$home" && chmod 700 "$home"
    password=$(/usr/bin/openssl rand -hex 24)
    printf '%s' "$password" > "$home/password.txt" && chmod 600 "$home/password.txt"
    work=$(mktemp -d)
    cat > "$work/req.cnf" <<'CNF'
[req]
distinguished_name=dn
x509_extensions=ext
prompt=no
[dn]
CN=Noteelus Local Signing
[ext]
keyUsage=critical,digitalSignature
extendedKeyUsage=critical,codeSigning
basicConstraints=critical,CA:false
CNF
    # The system's openssl: Homebrew's writes a PKCS12 the Keychain cannot read
    /usr/bin/openssl req -x509 -newkey rsa:2048 -nodes -keyout "$work/key.pem" -out "$home/cert.pem" -days 3650 -config "$work/req.cnf" 2>/dev/null
    /usr/bin/openssl pkcs12 -export -inkey "$work/key.pem" -in "$home/cert.pem" -out "$work/id.p12" -passout "pass:$password" -name "Noteelus Local Signing"
    # A keychain of its own: the login keychain and its search list are left alone
    security create-keychain -p "$password" "$keychain"
    security set-keychain-settings "$keychain"
    security unlock-keychain -p "$password" "$keychain"
    security import "$work/id.p12" -k "$keychain" -P "$password" -T /usr/bin/codesign >/dev/null
    security set-key-partition-list -S apple-tool:,apple: -s -k "$password" "$keychain" >/dev/null
    rm -rf "$work"
    echo "Made the signing identity in $home"
fi

security unlock-keychain -p "$(cat "$home/password.txt")" "$keychain"
identity=$(/usr/bin/openssl x509 -in "$home/cert.pem" -noout -fingerprint -sha1 | sed 's/.*=//; s/://g')
# The entitlements the build gave the launcher stay (the Java runtime needs them under the
# hardened runtime); only who signed changes
codesign --force --deep --preserve-metadata=entitlements,flags --keychain "$keychain" --sign "$identity" "$app" 2>/dev/null
codesign --verify --strict "$app"
codesign -d -r- "$app" 2>&1 | grep -q "certificate leaf" || { echo "The app is not signed with the local identity"; exit 1; }
