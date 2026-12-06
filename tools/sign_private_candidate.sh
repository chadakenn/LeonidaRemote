#!/usr/bin/env bash
# Invoked only by an explicit workflow_dispatch. Never publishes an APK.
set -euo pipefail
umask 077
test -n "${KEYSTORE_B64:-}" && test -n "${STORE_PASSWORD:-}" && test -n "${CERT_SHA256:-}"
test -n "${RECIPIENT_CERTIFICATE:-}"
work=$(mktemp -d "$RUNNER_TEMP/private-signing.XXXXXX")
trap 'rm -rf "$work"' EXIT
printf '%s' "$RECIPIENT_CERTIFICATE" > "$work/recipient.pem"
openssl x509 -in "$work/recipient.pem" -noout -checkend 0
printf '%s' "$KEYSTORE_B64" | base64 --decode > "$work/release.p12"
unset KEYSTORE_B64 RECIPIENT_CERTIFICATE
sdk_tools="$ANDROID_HOME/build-tools/35.0.0"
unsigned=android/app/build/outputs/apk/release/app-release-unsigned.apk
"$sdk_tools/aapt" dump badging "$unsigned" > "$work/package.txt"
grep -q "^package: name='dev.leonidaremote' versionCode='600' versionName='0.6.0-dev'" "$work/package.txt"
"$sdk_tools/zipalign" -f -p 4 "$unsigned" "$work/aligned.apk"
"$sdk_tools/apksigner" sign --ks "$work/release.p12" --ks-type PKCS12 --ks-key-alias leonidaremote \
  --ks-pass env:STORE_PASSWORD --key-pass env:STORE_PASSWORD --out "$work/candidate.apk" "$work/aligned.apk"
unset STORE_PASSWORD
"$sdk_tools/apksigner" verify --verbose --print-certs "$work/candidate.apk" > "$work/certificate.txt"
actual=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' "$work/certificate.txt")
expected=$(printf '%s' "$CERT_SHA256" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] && test "$actual" = "$expected"
mkdir -p dist
# Authenticated CMS encryption: only the local recipient private key can open it.
openssl cms -encrypt -binary -aes-256-gcm -outform DER -in "$work/candidate.apk" \
  -out dist/candidate.apk.cms "$work/recipient.pem"
sha256sum "$work/candidate.apk"
printf 'Pinned signing certificate verified. Only the encrypted candidate is uploaded. Publication gate unchanged.\n'
