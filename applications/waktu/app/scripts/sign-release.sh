#!/usr/bin/env bash
# Signs the R8 release APK. The keystore and password stay outside the repo.
# Override paths with WAKTU_KEYSTORE / WAKTU_KEYSTORE_PASSWORD_FILE if needed.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/waktu/jdk-17}"
ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
SIGN_DIR="${WAKTU_SIGNING_DIR:-$HOME/.local/share/waktu/signing}"
KEYSTORE="${WAKTU_KEYSTORE:-$SIGN_DIR/waktu-release.jks}"
PASSWORD_FILE="${WAKTU_KEYSTORE_PASSWORD_FILE:-$SIGN_DIR/keystore-password}"
KEY_ALIAS="${WAKTU_KEY_ALIAS:-waktu-release}"

INPUT="${1:-$ROOT/build/outputs/apk/release/Waktu-release-unsigned.apk}"
OUTPUT="${2:-$ROOT/build/outputs/apk/release/Waktu-release-signed.apk}"
ALIGNED="$ROOT/build/outputs/apk/release/Waktu-release-aligned.apk"
BUILD_TOOLS="${ANDROID_BUILD_TOOLS:-$ANDROID_HOME/build-tools/36.0.0}"

for path in "$JAVA_HOME/bin/keytool" "$KEYSTORE" "$PASSWORD_FILE" "$BUILD_TOOLS/apksigner" "$BUILD_TOOLS/zipalign"; do
  if [ ! -e "$path" ]; then
    echo "Missing signing prerequisite: $path" >&2
    echo "Keystore setup is local and intentionally not committed." >&2
    exit 1
  fi
done

export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
"$BUILD_TOOLS/zipalign" -f -p 4 "$INPUT" "$ALIGNED"
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "file:$PASSWORD_FILE" \
  --key-pass "file:$PASSWORD_FILE" \
  --out "$OUTPUT" \
  "$ALIGNED"
rm -f "$ALIGNED"
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$OUTPUT"
sha256sum "$OUTPUT"
