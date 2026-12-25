#!/usr/bin/env bash
set -euo pipefail
umask 077

: "${SIGNING_KEY:?Missing signing key}" "${KEY_ALIAS:?Missing alias}"
: "${KEY_STORE_PASSWORD:?Missing store password}" "${KEY_PASSWORD:?Missing key password}"
: "${VERSION_NAME:?Missing release version}"
apksigner="$ANDROID_HOME/build-tools/37.0.0/apksigner"
store=$(mktemp)
trap 'rm -f "$store"' EXIT
printf '%s' "$SIGNING_KEY" | base64 --decode > "$store"
unset SIGNING_KEY

mkdir -p signed
apk="signed/Runatal-$VERSION_NAME.apk"
aab="signed/Runatal-$VERSION_NAME.aab"
"$apksigner" sign --ks "$store" --ks-key-alias "$KEY_ALIAS" \
    --ks-pass env:KEY_STORE_PASSWORD --key-pass env:KEY_PASSWORD \
    --out "$apk" app/build/outputs/apk/release/app-release-unsigned.apk
"$apksigner" verify --verbose "$apk"

jarsigner -keystore "$store" -storepass:env KEY_STORE_PASSWORD -keypass:env KEY_PASSWORD \
    -signedjar "$aab" app/build/outputs/bundle/release/app-release.aab "$KEY_ALIAS"
jarsigner -verify -strict -keystore "$store" -storepass:env KEY_STORE_PASSWORD "$aab" "$KEY_ALIAS"
