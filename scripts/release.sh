#!/bin/sh
# Builds the release APK exactly as F-Droid does (unsigned), then signs a copy with our release key.
# The signing key never enters this repository. Point SENDVIS_SIGNING at a properties file kept elsewhere:
#   storeFile=/path/to/sendvis-release.jks
#   storePassword=...
#   keyAlias=sendvis
#   keyPassword=...
# Usage: SENDVIS_SIGNING=/path/to/sendvis-release.properties scripts/release.sh
# Output: dist/sendvis-<versionName>.apk and its .sha256 (dist/ is git-ignored). See docs/release.md.
set -eu
cd "$(dirname "$0")/.."

: "${SENDVIS_SIGNING:?set SENDVIS_SIGNING to the signing properties file (see docs/release.md)}"
prop() { sed -n "s/^$1=//p" "$SENDVIS_SIGNING"; }
STORE=$(prop storeFile); ALIAS=$(prop keyAlias)
SENDVIS_STORE_PASS=$(prop storePassword); SENDVIS_KEY_PASS=$(prop keyPassword)
export SENDVIS_STORE_PASS SENDVIS_KEY_PASS

SDK=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
BT=$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)

if [ -n "$(git status --porcelain)" ]; then echo "Working tree is not clean; commit first." >&2; exit 1; fi

./gradlew --quiet clean testDebugUnitTest assembleRelease
VERSION=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
UNSIGNED=app/build/outputs/apk/release/app-release-unsigned.apk
OUT=dist/sendvis-$VERSION.apk
mkdir -p dist

"$BT/zipalign" -c -P 16 4 "$UNSIGNED"
# --alignment-preserved: keep Gradle's zip layout byte for byte. Without it apksigner adds alignment padding to
# entry headers, and F-Droid (which copies our signature onto its own unsigned build) can no longer verify the APK.
"$BT/apksigner" sign --alignment-preserved true \
  --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
  --ks "$STORE" --ks-key-alias "$ALIAS" \
  --ks-pass env:SENDVIS_STORE_PASS --key-pass env:SENDVIS_KEY_PASS --out "$OUT" "$UNSIGNED"
rm -f "$OUT.idsig"
# The signed APK must be the unsigned one plus only the APK Signing Block (what F-Droid's signature copy expects).
python3 - "$UNSIGNED" "$OUT" <<'PY'
import struct, sys
u, s = (open(f, "rb").read() for f in sys.argv[1:3])
eocd = u.rfind(b"PK\x05\x06")
cd_start = struct.unpack("<I", u[eocd + 16:eocd + 20])[0]
if s[:cd_start] != u[:cd_start]:
    sys.exit("Signed APK changed the zip entries; F-Droid could not reproduce it.")
print("Zip entries byte-identical to the unsigned build.")
PY
"$BT/apksigner" verify --print-certs "$OUT" | grep -E "certificate (DN|SHA-256 digest)"
(cd dist && shasum -a 256 "sendvis-$VERSION.apk" > "sendvis-$VERSION.apk.sha256" && cat "sendvis-$VERSION.apk.sha256")
echo "Ready: $OUT (tag v$VERSION, upload to the GitHub release)"
